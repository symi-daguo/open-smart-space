/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.KbDocumentRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbDocumentDO;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbChunkMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbDocumentMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * 知识库文档的增删查 + 建库触发
 *
 * <h3>上传为什么只做「存文件 + 落一行 status=0 + 异步建库」</h3>
 * 解析 + 向量化一份 300 页手册要几十秒，同步做完必然撞网关超时，前端也一直转圈。
 * 这里落库后立刻返回 docId，列表页轮询 status 就能看到 0→1→2→3 的推进；
 * 失败原因写在 error_msg 里，用户不用猜。
 *
 * <h3>为什么文件存 infra 而不是自己写磁盘</h3>
 * 项目里 infra_file 已经支持本地 / 七牛 / OSS / MinIO / S3 五种存储，
 * 自己写本地盘会出现「图片在 OSS、手册在本地」的分裂，换机器就丢。
 * 与电子合同（ContractFileStore）保持同一套。
 */
@Slf4j
@Service
public class KbDocumentService {

    /** 支持的扩展名。与 KbDocumentParser 的白名单必须一致，否则会出现「能上传但解析报不支持」 */
    private static final List<String> SUPPORTED_EXT = List.of("pdf", "docx", "doc", "txt", "md");

    /** 文件统一放这个目录，便于运维按目录做备份/清理 */
    private static final String DIRECTORY = "kb";

    /** 文档就绪状态：与 KbRetrieveService 的 STATUS_READY 一致 */
    private static final int STATUS_READY = 3;

    @Resource
    private KbDocumentMapper kbDocumentMapper;

    @Resource
    private KbChunkMapper kbChunkMapper;

    @Resource
    private KbIndexService kbIndexService;

    @Resource
    private KbEmbeddingConfigService kbEmbeddingConfigService;

    @Resource
    private FileApi infraFileApi;

    @Resource
    private FileMapper infraFileMapper;

    @Resource
    private FileService infraFileService;

    // ==================== 查询 ====================

    /**
     * 分页
     *
     * 按 create_time desc：用户刚传的文档要排在第一条，否则传完找不到自己那份。
     * （数据层的 selectPage 是按 id desc，单机雪花 id 与时间同向，但导入/迁移进来的
     *   数据 id 是生成时刻而非业务时间，用 create_time 更稳。）
     */
    public PageResult<KbDocumentRespVO> getDocPage(Integer pageNo, Integer pageSize, String name, Integer status) {
        PageParam pageParam = new PageParam();
        pageParam.setPageNo(pageNo == null || pageNo < 1 ? 1 : pageNo);
        pageParam.setPageSize(pageSize == null || pageSize < 1 ? 10 : pageSize);

        PageResult<KbDocumentDO> page = kbDocumentMapper.selectPage(pageParam,
                new LambdaQueryWrapperX<KbDocumentDO>()
                        .eq(KbDocumentDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                        .likeIfPresent(KbDocumentDO::getName, StrUtil.trim(name))
                        .eqIfPresent(KbDocumentDO::getStatus, status)
                        .orderByDesc(KbDocumentDO::getCreateTime)
                        .orderByDesc(KbDocumentDO::getId));

        List<KbDocumentDO> docs = page.getList();
        // 仅在 embedding 就绪时才需要算「待重建」：未就绪时关键词模式是预期状态，不提示重建
        boolean ready = kbEmbeddingConfigService.isReady(TenantContextHolder.getRequiredTenantId());
        Set<Long> nullEmbeddingDocIds = ready ? loadNullEmbeddingDocIds(docs) : Set.of();
        List<KbDocumentRespVO> list = docs.stream()
                .map(doc -> toRespVO(doc, ready, nullEmbeddingDocIds)).collect(Collectors.toList());
        return new PageResult<>(list, page.getTotal());
    }

    public KbDocumentRespVO getDoc(Long id) {
        KbDocumentDO doc = validateExists(id);
        boolean ready = kbEmbeddingConfigService.isReady(doc.getTenantId());
        Set<Long> nullEmbeddingDocIds = Set.of();
        if (ready && Integer.valueOf(STATUS_READY).equals(doc.getStatus())) {
            nullEmbeddingDocIds = kbChunkMapper.selectDocIdsWithNullEmbedding(List.of(doc.getId()));
        }
        return toRespVO(doc, ready, nullEmbeddingDocIds);
    }

    /** 详情查询：不存在时抛 KB_DOC_NOT_EXISTS（其它 Service 复用） */
    public KbDocumentDO validateExists(Long id) {
        KbDocumentDO doc = id == null ? null : kbDocumentMapper.selectById(id);
        if (doc == null) {
            throw exception(KB_DOC_NOT_EXISTS);
        }
        return doc;
    }

    // ==================== 上传 ====================

    /**
     * 上传并异步建库
     *
     * @param file    原始文件
     * @param brandId 归属品牌，可空（空 = 全租户公共知识，任何品牌都能检索到）
     * @param name    展示名，可空（空 = 用原文件名）
     * @return 文档 id
     */
    public Long upload(MultipartFile file, Long brandId, String name) {
        if (file == null || file.isEmpty()) {
            throw exception(KB_DOC_UPLOAD_EMPTY);
        }
        String originalName = sanitizeFileName(file.getOriginalFilename());
        String ext = extension(originalName);
        if (!SUPPORTED_EXT.contains(ext)) {
            throw exception(KB_DOC_UNSUPPORTED_TYPE);
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception e) {
            log.error("[upload][读取上传文件失败 name({})]", originalName, e);
            throw exception(KB_DOC_UPLOAD_EMPTY);
        }
        if (bytes.length == 0) {
            throw exception(KB_DOC_UPLOAD_EMPTY);
        }

        // 不传 file.getContentType()：那是客户端声明，可以伪造。
        // 传 null 让 infra 用 Tika 按内容探测，比自己声明更准（同 ContractFileStore.storeImage）。
        String url = infraFileApi.createFile(bytes, originalName, DIRECTORY, null);

        Long tenantId = TenantContextHolder.getRequiredTenantId();
        KbDocumentDO doc = new KbDocumentDO();
        // 表无自增序列，雪花必须显式给（MP 的 ASSIGN_ID 在 insert(DO) 时会填，但这里显式更直观）
        doc.setId(IdWorker.getId());
        doc.setTenantId(tenantId);
        doc.setBrandId(brandId);
        doc.setName(StrUtil.blankToDefault(name, originalName));
        doc.setFileUrl(url);
        doc.setFileType(ext);
        doc.setFileSize((long) bytes.length);
        doc.setChunkCount(0);
        doc.setStatus(0);
        doc.setEnabled(1);
        kbDocumentMapper.insert(doc);

        // 租户 id 必须由这里显式传：异步线程里没有租户上下文
        kbIndexService.indexAsync(tenantId, doc.getId());

        log.info("[upload][tenantId({}) docId({}) name({}) size({}) 已入队建库]",
                tenantId, doc.getId(), doc.getName(), bytes.length);
        return doc.getId();
    }

    // ==================== 删除 / 重建 ====================

    /**
     * 删除
     *
     * 三步：逻辑删文档（保留可追溯的痕迹，出事能查是谁删的）→ 物理删分块（块是可再生的派生数据，
     * 逻辑删会把死向量留在 HNSW 索引里稀释召回）→ 尽力删存储文件。
     *
     * 为什么删文件失败只记 warn：文件在 OSS 上时删除依赖外网，失败一次就整笔回滚会让用户
     * 反复点删除；文档已经不可见了，残留文件最多占点存储，可以靠运维脚本扫孤儿文件。
     */
    public void deleteDoc(Long id) {
        KbDocumentDO doc = validateExists(id);
        kbDocumentMapper.deleteById(id);

        try {
            int deleted = kbChunkMapper.deleteByDocId(id);
            log.info("[deleteDoc][docId({}) 清理分块 {} 条]", id, deleted);
        } catch (Exception e) {
            log.warn("[deleteDoc][docId({}) 清理分块失败，留待重建/运维清理]", id, e);
        }

        try {
            FileDO file = StrUtil.isBlank(doc.getFileUrl()) ? null : infraFileMapper.selectByUrl(doc.getFileUrl());
            if (file != null) {
                infraFileService.deleteFile(file.getId());
            }
        } catch (Exception e) {
            log.warn("[deleteDoc][docId({}) fileUrl({}) 删除存储文件失败（不阻断）]",
                    id, doc.getFileUrl(), e);
        }
    }

    /** 重建索引（异步）：改了切块参数或换了 embedding 模型后调用 */
    public void rebuild(Long id) {
        KbDocumentDO doc = validateExists(id);
        Long tenantId = doc.getTenantId() != null ? doc.getTenantId() : TenantContextHolder.getRequiredTenantId();
        kbIndexService.rebuildAsync(tenantId, id);
    }

    // ==================== 工具 ====================

    /**
     * 文件名清洗
     *
     * 有的浏览器（老 IE、部分安卓 webview）会把完整路径当文件名传上来
     * （{@code C:\Users\x\产品手册.pdf}），直接拿去当 name 展示会带一长串盘符；
     * 更糟的是当目录名传给存储后端。这里只取最后一段。
     */
    private static String sanitizeFileName(String original) {
        String name = StrUtil.nullToEmpty(original).trim();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        return name;
    }

    private static String extension(String fileName) {
        String name = StrUtil.nullToEmpty(fileName).toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

    /** DO → VO（基础字段），顺带把状态翻译成中文 */
    static KbDocumentRespVO toRespVO(KbDocumentDO doc) {
        KbDocumentRespVO vo = new KbDocumentRespVO();
        vo.setId(doc.getId());
        vo.setBrandId(doc.getBrandId());
        vo.setName(doc.getName());
        vo.setFileUrl(doc.getFileUrl());
        vo.setFileType(doc.getFileType());
        vo.setFileSize(doc.getFileSize());
        vo.setPageCount(doc.getPageCount());
        vo.setCharCount(doc.getCharCount());
        vo.setChunkCount(doc.getChunkCount());
        vo.setStatus(doc.getStatus());
        vo.setStatusLabel(statusLabel(doc.getStatus()));
        vo.setErrorMsg(doc.getErrorMsg());
        // 库里是 smallint（1/0），接口层统一给 Boolean，前端 el-switch/标签都能直接用
        vo.setEnabled(!Integer.valueOf(0).equals(doc.getEnabled()));
        vo.setCreateTime(doc.getCreateTime());
        return vo;
    }

    /**
     * DO → VO，并补「是否需要重建」标记
     *
     * 条件全部满足才为 true：embedding 已就绪 + 文档状态为就绪（3）+ 存在向量为空的分块。
     * nullEmbeddingDocIds 由调用方按页批量查好，避免逐条查库造成 N+1。
     */
    private KbDocumentRespVO toRespVO(KbDocumentDO doc, boolean ready, Set<Long> nullEmbeddingDocIds) {
        KbDocumentRespVO vo = toRespVO(doc);
        vo.setNeedsRebuild(ready
                && Integer.valueOf(STATUS_READY).equals(doc.getStatus())
                && nullEmbeddingDocIds.contains(doc.getId()));
        return vo;
    }

    /** 批量捞回「就绪但存在空向量分块」的文档 id（未就绪或非就绪状态不参与） */
    private Set<Long> loadNullEmbeddingDocIds(List<KbDocumentDO> docs) {
        List<Long> docIds = docs.stream()
                .filter(d -> Integer.valueOf(STATUS_READY).equals(d.getStatus()))
                .map(KbDocumentDO::getId)
                .collect(Collectors.toList());
        if (docIds.isEmpty()) {
            return Set.of();
        }
        return kbChunkMapper.selectDocIdsWithNullEmbedding(docIds);
    }

    /**
     * 状态文案
     *
     * 与 kb_document.status 的注释严格一一对应（0待解析 1解析中 2向量化中 3就绪 4失败 5扫描件）。
     * 未知值返回「未知」而不是抛异常：库里将来多一个状态时，列表页不该整页 500。
     */
    static String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case 0 -> "待解析";
            case 1 -> "解析中";
            case 2 -> "向量化中";
            case 3 -> "已就绪";
            case 4 -> "失败";
            case 5 -> "扫描件不支持";
            default -> "未知";
        };
    }
}
