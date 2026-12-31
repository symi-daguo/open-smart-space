/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductModelIngestReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductModelIngestRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PrdProduct3dModelDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.PrdProduct3dModelMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PRODUCT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ProductModelErrorCode.*;

/**
 * 产品 3D 模型 Service 实现
 *
 * <p><b>为什么不走 infra 文件服务</b>
 * 库里 5 条 infra_file_config 全是上游示例桶且 master=false（未启用），GLB 又要求
 * 「URL 带 hash 可永久缓存 + 由 nginx 直接发静态文件」，所以落本机目录、由 nginx 按
 * /models/ 静态服务，库里只存相对路径。换域名不用刷库。
 *
 * <p><b>为什么校验全在服务端</b>
 * 设计师本机脚本只负责生成，机器上有没有跑过 validate-glb.py 不可信；入库口必须自己再判一次，
 * 否则 3 万面的模型进了库，首个打开详情页的客户就要等十几秒。
 */
@Service
@Validated
@Slf4j
public class ProductModelServiceImpl implements ProductModelService {

    /** 默认材质风格 */
    private static final String DEFAULT_MATERIAL_STYLE = "default";

    /** 材质风格白名单：小写字母、数字、下划线、横线（会拼进 URL，不能放开特殊字符） */
    private static final Pattern MATERIAL_STYLE_PATTERN = Pattern.compile("^[a-z0-9_-]{1,32}$");

    /** 落盘文件名：{productId}-L{lod}-{hash8}.glb，只允许这几类字符，顺带挡掉路径穿越 */
    private static final Pattern FILENAME_PATTERN = Pattern.compile("^\\d+-L[12]-[a-f0-9]{8}\\.glb$");

    /** 文件 URL 前缀：nginx 把 /models/ 映射到本机目录 */
    private static final String URL_PREFIX = "/models/";

    /**
     * 模型根目录
     *
     * 必须在配置里指到「已挂盘、已备份」的目录；默认值与运维文档一致，容器内记得挂 volume。
     */
    @Value("${yudao.product-model.dir:/opt/smart-space/models}")
    private String modelDir;

    @Resource
    private ProductMapper productMapper;

    @Resource
    private PrdProduct3dModelMapper product3dModelMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductModelIngestRespVO ingest(ProductModelIngestReqVO reqVO, byte[] file) {
        if (reqVO == null || reqVO.getProductId() == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        // 1. 产品必须存在（拦截器已按租户过滤，跨租户的 id 查不到）
        ProductDO product = productMapper.selectById(reqVO.getProductId());
        if (product == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        Long productId = product.getId();

        // 2. LOD：L0 由前端程序化生成，不入库
        Integer lod = reqVO.getLod();
        if (lod == null || (lod != 1 && lod != 2)) {
            throw exception(PRODUCT_MODEL_LOD_INVALID);
        }
        if (file == null || file.length == 0) {
            throw exception(PRODUCT_MODEL_UPLOAD_EMPTY);
        }

        // 3. 容器 / 结构 / 面数 / 包围盒 / 贴图（有错直接拒，错误逐条带出）
        GlbInspector.Inspection inspection = GlbInspector.inspect(file);
        if (!inspection.ok()) {
            throw exception(PRODUCT_MODEL_GLB_INVALID, String.join("；", inspection.errors()));
        }

        // 4. 声明尺寸（毫米 → 米）与实测包围盒比对，容差 5%
        validateSize(productId, inspection.bbox(), reqVO);

        // 5. 面数与体积按 LOD 取上限
        GlbInspector.Limits limits = GlbInspector.limitsForLod(lod);
        if (inspection.triangles() > limits.maxTriangles()) {
            throw exception(PRODUCT_MODEL_TRIANGLES_EXCEEDED, inspection.triangles(), lod, limits.maxTriangles());
        }
        if (file.length > limits.maxBytes()) {
            throw exception(PRODUCT_MODEL_FILE_TOO_LARGE, kb(file.length), lod, limits.maxBytes() / 1024);
        }

        // 6. 内容哈希：去重 + 不可变 URL
        String fileHash = sha256Hex(file);

        // 7. 幂等：同产品同 LOD 同内容已经入过库就直接返回旧行，不重写文件
        PrdProduct3dModelDO existing = product3dModelMapper.selectByProductLodHash(productId, lod, fileHash);
        if (existing != null) {
            log.info("[ingest][产品({}) LOD({}) 模型已存在，复用 id({})]", productId, lod, existing.getId());
            return toIngestResp(existing, inspection);
        }

        // 8. 落盘：{dir}/{productId}/{productId}-L{lod}-{hash8}.glb
        String materialStyle = normalizeMaterialStyle(reqVO.getMaterialStyle());
        String filename = buildFilename(productId, lod, fileHash);
        Path target = resolveTargetPath(productId, filename);
        boolean preExisting = Files.exists(target);
        writeFile(target, file);

        // 9/10. 停用旧版本并插入新行；DB 失败时把刚写的文件删掉，避免留下孤儿文件
        try {
            int disabled = product3dModelMapper.disableOtherVersions(productId, lod, fileHash);
            PrdProduct3dModelDO row = buildRow(product, reqVO, inspection, file, fileHash, filename, materialStyle);
            product3dModelMapper.insert(row);
            log.info("[ingest][产品({}) LOD({}) 入库 id({})，停用旧版本 {} 行]",
                    productId, lod, row.getId(), disabled);
            return toIngestResp(row, inspection);
        } catch (RuntimeException e) {
            // 只删「本次新建且没有被任何行引用」的文件：
            // 并发上传同一份内容时，另一个请求可能刚用同一个路径写完并入库，
            // 这里无条件删会把别人的文件删掉（文件名是内容寻址的，路径相同即同一份内容）。
            // 事务已进入回滚态时这条查询本身可能失败，失败就按「没被引用」处理即可。
            boolean referenced = false;
            if (!preExisting) {
                try {
                    referenced = product3dModelMapper.selectByProductLodHash(productId, lod, fileHash) != null;
                } catch (Exception ignored) {
                    // 事务已 aborted：忽略，按未引用处理
                }
            }
            if (!referenced) {
                deleteQuietly(target);
            }
            throw e;
        }
    }

    @Override
    public List<PrdProduct3dModelDO> listByProduct(Long productId) {
        if (productId == null) {
            return List.of();
        }
        if (productMapper.selectById(productId) == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }
        return product3dModelMapper.selectListByProductId(productId);
    }

    // ==================== 私有方法 ====================

    /**
     * 尺寸校验：声明值（毫米）换算成米后与实测包围盒比对，任一轴超过 5% 就拒绝
     *
     * <p>报错必须写清「哪一轴、实测多少、声明多少、偏差几成」—— 只说「尺寸不符」，
     * 设计师要来回试好几轮才知道是建模单位错了还是产品册数据填错了。
     */
    private void validateSize(Long productId, GlbInspector.Bbox bbox, ProductModelIngestReqVO reqVO) {
        double expectW = toMeters(reqVO.getExpectW());
        double expectH = toMeters(reqVO.getExpectH());
        double expectD = toMeters(reqVO.getExpectD());
        double[] actual = {bbox.w(), bbox.h(), bbox.d()};
        double[] expect = {expectW, expectH, expectD};
        String[] axisNames = {"宽", "高", "厚"};

        List<String> bad = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            if (expect[i] <= 0) {
                continue;
            }
            double diff = Math.abs(actual[i] - expect[i]) / expect[i];
            if (diff > GlbInspector.SIZE_TOLERANCE) {
                bad.add(String.format(Locale.ROOT, "%s：实测 %.4fm / 声明 %.4fm，偏差 %.1f%%",
                        axisNames[i], actual[i], expect[i], diff * 100));
            }
        }
        if (!bad.isEmpty()) {
            log.warn("[validateSize][产品({}) 尺寸不符：{}]", productId, String.join("；", bad));
            throw exception(PRODUCT_MODEL_SIZE_MISMATCH,
                    String.join("；", bad) + "（容差 " + (int) (GlbInspector.SIZE_TOLERANCE * 100) + "%）");
        }
    }

    private double toMeters(BigDecimal millimeters) {
        return millimeters == null ? 0D
                : millimeters.divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP).doubleValue();
    }

    private String normalizeMaterialStyle(String materialStyle) {
        String value = StrUtil.trimToNull(materialStyle);
        if (value == null) {
            return DEFAULT_MATERIAL_STYLE;
        }
        if (!MATERIAL_STYLE_PATTERN.matcher(value).matches()) {
            throw exception(PRODUCT_MODEL_MATERIAL_STYLE_INVALID, value);
        }
        return value;
    }

    private String buildFilename(Long productId, Integer lod, String fileHash) {
        return productId + "-L" + lod + "-" + fileHash.substring(0, 8) + ".glb";
    }

    /**
     * 目标路径：根目录 + 数字产品号 + 文件名，且必须落在根目录内
     *
     * <p>productId 是 Long、hash 是自家算的 hex，本来就不带路径分隔符；
     * 这里的 normalize + startsWith 是第二道闸 —— 防止以后有人把文件名参数化后忘了校验。
     */
    private Path resolveTargetPath(Long productId, String filename) {
        if (!FILENAME_PATTERN.matcher(filename).matches()) {
            throw exception(PRODUCT_MODEL_FILE_WRITE_FAILED, "文件名校验失败：" + filename);
        }
        Path root = Paths.get(modelDir).toAbsolutePath().normalize();
        Path dir = root.resolve(String.valueOf(productId)).normalize();
        Path target = dir.resolve(filename).normalize();
        if (!dir.startsWith(root) || !target.startsWith(dir)) {
            throw exception(PRODUCT_MODEL_FILE_WRITE_FAILED, "目标路径越界：" + target);
        }
        return target;
    }

    private void writeFile(Path target, byte[] file) {
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, file,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw exception(PRODUCT_MODEL_FILE_WRITE_FAILED, e.getMessage());
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("[deleteQuietly][删除回滚文件失败：{}]", path, e);
        }
    }

    private PrdProduct3dModelDO buildRow(ProductDO product, ProductModelIngestReqVO reqVO,
                                         GlbInspector.Inspection inspection, byte[] file, String fileHash,
                                         String filename, String materialStyle) {
        PrdProduct3dModelDO row = new PrdProduct3dModelDO();
        row.setProductId(product.getId());
        row.setCategoryId(product.getCategoryId());
        row.setLod(reqVO.getLod());
        row.setFileUrl(URL_PREFIX + product.getId() + "/" + filename);
        row.setFileHash(fileHash);
        row.setFileSize(file.length);
        row.setTriangles(Math.toIntExact(inspection.triangles()));
        row.setBbox(inspection.bbox().toJson());
        row.setMaterialStyle(materialStyle);
        row.setStatus(PrdProduct3dModelMapper.STATUS_ENABLED);
        row.setRemark("解析校验通过并入库");
        return row;
    }

    private ProductModelIngestRespVO toIngestResp(PrdProduct3dModelDO row, GlbInspector.Inspection inspection) {
        ProductModelIngestRespVO resp = new ProductModelIngestRespVO();
        resp.setId(row.getId());
        resp.setFileUrl(row.getFileUrl());
        resp.setFileSize(row.getFileSize());
        resp.setFileHash(row.getFileHash());
        resp.setTriangles(row.getTriangles() == null ? inspection.triangles() : row.getTriangles().longValue());
        resp.setLod(row.getLod());
        ProductModelIngestRespVO.Bbox bbox = new ProductModelIngestRespVO.Bbox();
        GlbInspector.Bbox measured = inspection.bbox();
        bbox.setW(round4(measured.w()));
        bbox.setH(round4(measured.h()));
        bbox.setD(round4(measured.d()));
        resp.setBbox(bbox);
        return resp;
    }

    private Double round4(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    private long kb(long bytes) {
        return Math.max(1L, Math.round(bytes / 1024.0));
    }

    private String sha256Hex(byte[] file) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file));
        } catch (NoSuchAlgorithmException e) {
            // JVM 必然内置 SHA-256，走到这里说明运行环境被裁剪过，属于部署问题
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", e);
        }
    }

}
