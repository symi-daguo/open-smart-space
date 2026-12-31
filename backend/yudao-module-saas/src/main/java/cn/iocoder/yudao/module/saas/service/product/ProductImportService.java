/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import java.util.HashSet;
import java.util.Deque;
import java.util.ArrayDeque;
import java.util.Comparator;
import cn.hutool.core.text.csv.CsvData;
import cn.hutool.core.text.csv.CsvReadConfig;
import cn.hutool.core.text.csv.CsvRow;
import cn.hutool.core.text.csv.CsvUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImportExecuteRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductImportPrecheckRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.BrandDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CategoryDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.SaasBrandMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.CategoryMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.fesod.sheet.FesodSheet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 产品批量导入
 *
 * 场景：客户要把原系统（智能空间平台 / 原系统平台）的 1.2 万条 SKU 一次性搬进来。
 * 手工录 12000 条是不可能的，而原系统导出的列名和我们字段名完全不一致，
 * 所以这里的核心不是「读 Excel」，是三件事：
 *   1. 表头别名识别 —— 让客户直接用原系统导出的表，不改列名；
 *   2. 幂等键 —— 同一份文件跑两遍不能变成两倍数据；
 *   3. 分批事务 —— 24 批各管各的，第 3 批挂了不影响前 2 批已经落库的 1000 条。
 *
 * 只有 CSV / XLSX 里的图片「地址」，不搬图片文件本身：
 * 12000 张图打包会到 GB 级，客户自己部署时难以搬运；URL 让图片仍由原系统/图床托管。
 * 代价是原系统下线后图片会失效 —— 这一点写在 docs/stages/M8-产品批量导入.md 里。
 *
 * 一个产品多张图（M12 追加）：除了「图片」列，还认「图片（多张）」列，用竖线或分号分隔。
 * 第一个 URL 同时写进 prd_product.image_url（主图）和 prd_product_image，
 * 其余只写图片表。只在产品新建时写图，更新时该产品已有图就跳过 —— 导入是幂等的，
 * 客户一定会重跑同一份文件，不跳过就会重复插图。
 *
 * 图片分组（M12 追加二）：认「产品组 / 图片分组 / 分组 / 产品分组」列。有值就按名字归类，
 * 库中没有的分组自动建顶级组，且在批次循环前一次性解析（同名只建一个，缓存跨批次传递）。
 */
@Service
@Slf4j
public class ProductImportService {

    /** 每批行数。500 行 ≈ 一次 insert batch 200-400ms，事务持锁时间短，失败只回滚 500 行 */
    private static final int BATCH_SIZE = 500;

    /**
     * 单次导入的行数上限。
     *
     * 演进过程：10000 → 20000 → 100000。
     * 第一次调大是因为原系统（智能空间平台）实际有 12102 条 SKU ——
     * 10000 会让客户被迫把一份文件拆成两半，而拆文件时最容易漏行/重行。
     * 现在放到 10 万，是因为真正的写入按 {@link #BATCH_SIZE}=500 分批，
     * 内存由「解析后的行数」决定（12102 行 × 24 列约 40MB），
     * 上限的作用只是拦住「误传了几十万行的表」，不是性能保护。
     *
     * 注意：这个值曾经在注释里写 20000 而代码是 100000，两者不一致过。
     * 改这个常量时请同步改这里，否则下一个人会按注释判断。
     *
     * 实测：12102 行 execute 耗时 1.2 秒（25 批 × 500）；10001 行耗时 670ms（21 批）。
     */
    private static final int MAX_ROWS_PER_IMPORT = 100000;
    /** 预检/执行返回的错误明细上限：1.2 万行全错时不能把 1.2 万条塞进响应 */
    private static final int MAX_ERRORS = 100;
    private static final int SAMPLE_SIZE = 3;
    /** 表头探测只看前 10 行：原系统导出常带标题行，不能假设第 1 行就是表头 */
    private static final int HEADER_SCAN_ROWS = 10;
    /** 同步执行的耗时告警线，与 docs 里的「5 万行改异步」对应 */
    private static final long SLOW_WARN_MS = 30_000L;

    private static final BigDecimal MAX_MONEY = new BigDecimal("9999999999.99");
    private static final int NAME_MAX = 128;
    private static final int MODEL_MAX = 64;
    private static final int BARCODE_MAX = 64;
    private static final int UNIT_MAX = 16;
    private static final int URL_MAX = 512;
    /** prd_product_image.url 是 varchar(500)，多图这一列按图片表的列宽校验 */
    private static final int IMAGE_URL_MAX = 500;

    /** 行级提醒最多列多少条，避免一个文件刷出几千条 tips */
    private static final int MAX_WARNINGS = 20;

    /**
     * 文件级错误码
     *
     * 本轮的改动边界不含 ErrorCodeConstants，先在这里用 1_100_002_1xx 段临时占位，
     * 正式收敛时挪进 ErrorCodeConstants（1_100_002_100 ~ 1_100_002_199 已被本类独占）。
     */
    private static final Integer ERR_FILE_INVALID = 1_100_002_100;

    /**
     * 表头别名表
     *
     * key 是系统字段名（也是预检结果里展示的名字），value 是该字段能认的列名。
     * 匹配规则是「归一化后完全相等」，不是 contains ——
     * 用 contains 的话「成本价」会被「价」抢走，「最低零售价」会被「零售价」抢走，错得悄无声息。
     */
    private static final Map<String, String[]> COLUMN_ALIASES = new LinkedHashMap<>();

    static {
        COLUMN_ALIASES.put("name", new String[]{"产品名称", "名称", "品名", "商品名称", "产品名", "name", "productname"});
        COLUMN_ALIASES.put("model", new String[]{"型号", "规格型号", "产品型号", "规格", "model", "spec"});
        COLUMN_ALIASES.put("barcode", new String[]{"条码", "条形码", "商品编码", "产品编码", "SKU", "编码", "货号",
                "barcode", "code", "skucode", "productcode"});
        COLUMN_ALIASES.put("categoryName", new String[]{"类别", "分类", "产品类别", "产品分类", "类目",
                // 原系统（智能空间平台）产品库导出的列名，带「树」是因为它支持多级
                "产品类别树",
                "category", "categoryname"});
        COLUMN_ALIASES.put("brandName", new String[]{"品牌", "品牌名称", "产品品牌", "brand", "brandname"});
        COLUMN_ALIASES.put("unit", new String[]{"单位", "计量单位", "unit"});
        COLUMN_ALIASES.put("marketPrice", new String[]{"市场价", "销售价", "零售价", "标准价", "价格", "单价",
                // 原系统：市场基准价（导出 24 列里的第 13 列）
                "市场基准价",
                "price", "marketprice", "saleprice", "retailprice"});
        COLUMN_ALIASES.put("costPrice", new String[]{"成本价", "进货价", "采购价", "成本", "cost", "costprice", "purchaseprice"});
        COLUMN_ALIASES.put("minRetailPrice", new String[]{"最低零售价", "最低价", "底价", "minprice", "minretailprice"});
        COLUMN_ALIASES.put("levelBasePrice", new String[]{"等级底价", "等级价", "基础价", "等级基准价"});
        COLUMN_ALIASES.put("installFee", new String[]{"安装费", "施工费", "固定安装费", "installfee", "install"});
        COLUMN_ALIASES.put("debugFee", new String[]{"调试费", "调测费", "debugfee", "debug"});
        COLUMN_ALIASES.put("enableSn", new String[]{"序列号管理", "序列号", "启用序列号"});
        COLUMN_ALIASES.put("enableBatch", new String[]{"批次号管理", "批次管理", "批次号"});
        COLUMN_ALIASES.put("showOnMap", new String[]{"点位图显示", "点位图"});
        COLUMN_ALIASES.put("allowDiscount", new String[]{"参与打折", "允许打折", "可打折"});
        COLUMN_ALIASES.put("countSurcharge", new String[]{"统计附加费", "附加费"});
        COLUMN_ALIASES.put("imageUrl", new String[]{"图片", "图片地址", "主图", "产品图片", "图片URL", "image", "img", "pic", "imageurl"});
        // 多图列：必须和单图列分开认，否则「a.jpg|b.jpg」会被当成一个 URL 判成非法。
        // 原系统的图片管理是一个产品挂多张，导出成 CSV 时最常见的写法就是竖线分隔。
        COLUMN_ALIASES.put("imageUrls", new String[]{"图片（多张）", "图片(多张)", "多图", "多张图片",
                "图片列表", "images", "imagelist"});
        // 图片分组：原系统按「产品组」组织图片，导出基本都带这一列。
        // 有这个值就归类（不存在自动建顶级组），没有就留空 —— 不为难客户改表头。
        COLUMN_ALIASES.put("imageGroup", new String[]{"产品组", "图片分组", "产品分组", "分组",
                "imagegroup", "imgroup", "group"});

        // 可见范围：导出（14 列）比导入模板多这一列，不认它就「导出的公开产品导回来变私有」
        COLUMN_ALIASES.put("scope", new String[]{"可见范围", "范围", "产品范围", "scope"});

        COLUMN_ALIASES.put("cadIcon", new String[]{"CAD图标", "图标", "cad"});
        COLUMN_ALIASES.put("intro", new String[]{"描述", "简介", "产品描述", "产品简介", "说明", "备注", "description", "desc", "intro", "remark"});
        COLUMN_ALIASES.put("baseParam", new String[]{"基本参数", "参数", "规格参数", "基础参数"});
        COLUMN_ALIASES.put("wiringPlan", new String[]{"布线方案", "接线图", "布线"});
        COLUMN_ALIASES.put("status", new String[]{"状态", "是否启用"});
    }

    /** 别名 → 字段 的反查表，静态初始化一次，避免每行每列都遍历 */
    private static final Map<String, String> HEADER_TO_FIELD = new HashMap<>();

    static {
        COLUMN_ALIASES.forEach((field, aliases) -> {
            for (String alias : aliases) {
                HEADER_TO_FIELD.put(normalizeHeader(alias), field);
            }
        });
    }

    @Resource
    private ProductMapper productMapper;
    @Resource
    private CategoryMapper categoryMapper;
    @Resource
    private SaasBrandMapper brandMapper;
    @Resource
    private ProductImageService productImageService;
    @Resource
    private TransactionTemplate transactionTemplate;

    // ==================== 模板下载 ====================

    /**
     * 输出导入模板（CSV）
     *
     * 用 CSV 不用 xlsx：客户拿记事本也能改，服务端不依赖模板文件；
     * 必须带 UTF-8 BOM，否则 Excel 双击打开中文全是乱码 —— 这是最常被投诉的一条。
     */
    public void writeTemplate(HttpServletResponse response) throws IOException {
        StringBuilder sb = new StringBuilder(1024);
        sb.append('\uFEFF');
        // 只保留两行说明，第 3 行必须是表头：scripts/verify-product-import.py 按行号断言表头位置
        sb.append("# 产品导入模板：第 2 行为表头，请勿改动列名；第 3-4 行为示例，导入前请删除或覆盖。「图片（多张）」用竖线或分号分隔，如 a.jpg|b.jpg，第一张是主图；「产品组」填图片分组名，不存在会自动创建。\n");
        sb.append("# 支持 .xlsx / .xls / .csv；CSV 必须存成 UTF-8（Excel「另存为 CSV UTF-8」）。\n");
        sb.append("产品名称,型号,条码,类别,品牌,单位,市场价,成本价,最低零售价,安装费,调试费,图片,图片（多张）,产品组,描述\n");
        sb.append("示例智能开关（导入前请删除）,MZ-QBKG-01,6900000000001,智能照明,原系统,个,1280.00,800.00,1180.00,100.00,50.00,https://example.com/img/switch.jpg,https://example.com/img/switch.jpg|https://example.com/img/switch-2.jpg,智能照明,零火单键开关\n");
        sb.append("示例窗帘电机（导入前请删除）,MZ-CL-02,6900000000002,智能遮阳,原系统,台,2380.00,1500.00,2180.00,200.00,0.00,https://example.com/img/curtain.jpg,,智能遮阳,静音轨道电机\n");
        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv;charset=UTF-8");
        response.addHeader("Content-Disposition", "attachment;filename=" + HttpUtils.encodeUtf8("产品导入模板.csv"));
        response.getOutputStream().write(sb.toString().getBytes(StandardCharsets.UTF_8));
        response.flushBuffer();
    }

    // ==================== 预检 ====================

    /**
     * 预检：只解析 + 校验，不写库
     *
     * 用户先看一眼「识别了哪些列、哪些列没认出来、前 3 行长什么样」，再点执行。
     * 不预检直接导 1.2 万行，错在哪儿只能靠猜。
     *
     * @param mergeDuplicateRows 是否把同条码/型号/名称的多行合并成一条（默认 false，行为与以前完全一致）
     */
    public ProductImportPrecheckRespVO precheck(MultipartFile file, boolean mergeDuplicateRows) {
        SheetData sheet = readSheet(file);
        Map<String, Integer> columns = mapColumns(sheet);
        List<ProductImportRow> parsed = parseRows(sheet, columns);
        int rawRowCount = parsed.size();
        List<ProductImportRow> rows = mergeDuplicateRows ? mergeDuplicateRows(parsed) : parsed;

        ProductImportPrecheckRespVO resp = new ProductImportPrecheckRespVO();
        resp.setTotalRows(rawRowCount);
        resp.setMergedRows(rawRowCount - rows.size());
        if (resp.getMergedRows() > 0) {
            resp.getTips().add("已按条码/型号/名称合并重复行：" + rawRowCount + " 行 → "
                    + rows.size() + " 条产品（减少 " + resp.getMergedRows() + " 行）");
        }
        buildColumnReport(sheet.headers, columns, resp);

        int invalidRows = 0;
        int errorCount = 0;
        int errorListed = 0;
        List<Map<String, Object>> samples = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        for (ProductImportRow row : rows) {
            checkDuplicateInFile(row, seen);
            if (row.hasError()) {
                invalidRows++;
                for (ProductImportRow.FieldError e : row.getErrors()) {
                    errorCount++;
                    if (errorListed < MAX_ERRORS) {
                        resp.getErrors().add(new ProductImportPrecheckRespVO.RowError(
                                row.getRowNo(), e.getField(), e.getValue(), e.getReason()));
                        errorListed++;
                    }
                }
            } else if (samples.size() < SAMPLE_SIZE) {
                samples.add(sampleOf(row));
            }
        }
        resp.setInvalidRows(invalidRows);
        resp.setValidRows(rows.size() - invalidRows);
        resp.setErrorCount(errorCount);
        resp.setSampleRows(samples);
        appendRowWarnings(rows, resp.getTips());
        if (errorCount > errorListed) {
            resp.getTips().add("共 " + errorCount + " 条错误，这里只列前 " + errorListed
                    + " 条；修完再预检一次即可看到剩下的");
        }
        if (rows.size() > 50_000) {
            resp.getTips().add("数据量 " + rows.size() + " 行，超过 5 万行时同步导入会超时，请联系我们改成异步任务");
        }
        log.info("[precheck][共 {} 行，可导入 {} 行，错误 {} 条]", resp.getTotalRows(), resp.getValidRows(), errorCount);
        return resp;
    }

    // ==================== 执行 ====================

    /**
     * 执行导入：解析 → 补齐类别/品牌 → 分 500 行一批落库
     *
     * @param updateExisting      命中幂等键时是否覆盖已有产品；false 时只统计到 skipped
     * @param autoCreateDimension 类别/品牌名称在库里找不到时是否自动创建
     * @param mergeDuplicateRows  是否把同条码/型号/名称的多行合并成一条（默认 false）
     */
    public ProductImportExecuteRespVO execute(MultipartFile file, boolean updateExisting,
                                              boolean autoCreateDimension, Integer scope,
                                              boolean mergeDuplicateRows) {
        long start = System.currentTimeMillis();
        ProductImportExecuteRespVO resp = new ProductImportExecuteRespVO();

        SheetData sheet = readSheet(file);

        final int writeScope = resolveScope(scope);


        Map<String, Integer> columns = mapColumns(sheet);
        List<ProductImportRow> parsed = parseRows(sheet, columns);
        int rawRowCount = parsed.size();
        List<ProductImportRow> rows = mergeDuplicateRows ? mergeDuplicateRows(parsed) : parsed;
        resp.setMergedRows(rawRowCount - rows.size());
        if (resp.getMergedRows() > 0) {
            resp.getTips().add("已按条码/型号/名称合并重复行：" + rawRowCount + " 行 → "
                    + rows.size() + " 条产品（减少 " + resp.getMergedRows() + " 行）");
        }
        appendRowWarnings(rows, resp.getTips());
        // 单次行数上限：宁可让调用方分批，也不要一次吃下十万行导致网关超时。
        // 一万行在本机约 0.6 秒，给慢环境留了 30 倍余量；
        // 上限只是为了拦住「一次传十万行」这种会打爆网关的用法，不是性能红线。
        if (rows.size() > MAX_ROWS_PER_IMPORT) {
            throw new ServiceException(1_100_002_101, String.format(
                    "单次最多导入 %d 行（本次 %d 行），请拆成 %d 份分批导入。"
                            + "分批导和一次导结果完全一样：按条码/型号/名称匹配，重复的行会更新，不会产生重复产品",
                    MAX_ROWS_PER_IMPORT, rows.size(),
                    (rows.size() + MAX_ROWS_PER_IMPORT - 1) / MAX_ROWS_PER_IMPORT));
        }

        // 1. 先剔除解析就有错的行（不参与落库，但要如实计入 failed）
        List<ProductImportRow> valid = new ArrayList<>(rows.size());
        Map<String, Integer> seen = new HashMap<>();
        for (ProductImportRow row : rows) {
            checkDuplicateInFile(row, seen);
            if (row.hasError()) {
                resp.addFailure(row.getRowNo(), joinReasons(row));
            } else {
                valid.add(row);
            }
        }

        // 2. 类别/品牌名称 → id（单独事务，量小；批次事务只负责产品本身）
        resolveDimensions(valid, autoCreateDimension, resp);

        // 不允许自动创建时，缺失的类别/品牌会在上一步把行标错，这里剔除并计入失败
        List<ProductImportRow> ready = new ArrayList<>(valid.size());
        for (ProductImportRow row : valid) {
            if (row.hasError()) {
                resp.addFailure(row.getRowNo(), joinReasons(row));
            } else {
                ready.add(row);
            }
        }

        // 3. 规划：每行先决定 insert 还是 update，避免把「判重」散在批次里
        ProductIndex index = loadIndex();
        List<PlannedRow> planned = plan(ready, index, updateExisting, resp);

        // 3.5 一次查出「待更新的产品里哪些已经有图」，后面的批次只查内存
        Set<Long> productsWithImages = loadProductsWithImages(planned);
        long multiImageRows = planned.stream().filter(p -> p.getRow().getImageUrls().size() > 1).count();
        if (multiImageRows > 0) {
            resp.getTips().add("有 " + multiImageRows + " 行填写了多张图片，会逐条写入产品图片；"
                    + "已存在的产品如果已经有图，本次会跳过不覆盖（避免重复导入产生重复图片）");
        }
        // 3.6 图片分组：批次循环之前一次性解析（含自动建组），结果作为参数传进每个批次 ——
        //     不能放 Service 字段里跨批次缓存：两个导入并发时会互相污染，而且失败批次回滚后
        //     缓存里还留着库里不存在的组 id
        Map<String, Long> imageGroupIds = resolveImportGroups(planned, resp);

        // 4. 分批写入，每批独立事务
        int batchCount = (planned.size() + BATCH_SIZE - 1) / BATCH_SIZE;
        resp.setBatchCount(batchCount);
        for (int i = 0; i < batchCount; i++) {
            int from = i * BATCH_SIZE;
            int to = Math.min(from + BATCH_SIZE, planned.size());
            List<PlannedRow> chunk = planned.subList(from, to);
            try {
                BatchStat stat = transactionTemplate.execute(
                        status -> writeBatch(chunk, writeScope, productsWithImages, imageGroupIds));
                if (stat != null) {
                    resp.setInserted(resp.getInserted() + stat.inserted);
                    resp.setUpdated(resp.getUpdated() + stat.updated);
                }
            } catch (Exception e) {
                // 单批失败不影响已提交的批次：这里只记这一批的 500 行，继续跑下一批
                resp.getFailedBatches().add(i + 1);
                String reason = "第 " + (i + 1) + " 批写入失败：" + rootMessage(e);
                for (PlannedRow pr : chunk) {
                    resp.addFailure(pr.getRow().getRowNo(), reason);
                }
                log.error("[execute][第 {}/{} 批写入失败，本批 {} 行]", i + 1, batchCount, chunk.size(), e);
            }
        }

        long cost = System.currentTimeMillis() - start;
        resp.setCostMs(cost);
        if (!resp.getFailedBatches().isEmpty()) {
            resp.getTips().add("第 " + resp.getFailedBatches() + " 批失败已整体回滚，其余批次已提交；"
                    + "修正这些行后重跑整份文件是安全的（同一条数据不会重复）");
        }
        if (cost > SLOW_WARN_MS) {
            // 12000 行正常 5-10 秒；超过 30 秒说明数据量或机器不对劲，先留告警
            log.warn("[execute][导入 {} 行耗时 {}ms，超过 {}ms 阈值。超过 5 万行必须改成异步任务 + 进度轮询]",
                    rows.size(), cost, SLOW_WARN_MS);
        }
        log.info("[execute][新增 {} 更新 {} 跳过 {} 失败 {} 耗时 {}ms]",
                resp.getInserted(), resp.getUpdated(), resp.getSkipped(), resp.getFailed(), cost);
        return resp;
    }

    /** 一个批次的写入，必须是同一个事务：insert 与 update 一起成功或一起回滚 */
    private BatchStat writeBatch(List<PlannedRow> chunk, int writeScope, Set<Long> productsWithImages,
                                 Map<String, Long> imageGroupIds) {
        List<ProductDO> inserts = new ArrayList<>(chunk.size());
        List<ProductImportRow> insertRows = new ArrayList<>(chunk.size());
        List<ProductDO> updates = new ArrayList<>(chunk.size());
        List<ProductImportRow> updateRows = new ArrayList<>(chunk.size());
        for (PlannedRow pr : chunk) {
            if (pr.targetId == null) {
                inserts.add(toInsertDO(pr.row, writeScope));
                insertRows.add(pr.row);
            } else {
                updates.add(toUpdateDO(pr.row, pr.targetId));
                updateRows.add(pr.row);
            }
        }
        if (!inserts.isEmpty()) {
            productMapper.insertBatch(inserts, BATCH_SIZE);
            // 多图跟着产品一起写，且在同一个事务里：
            // 产品插进去了图没插进去，是最糟的失败模式（客户以为导完了，其实图全丢了）。
            // insertBatch 用的是 ASSIGN_ID，插入后 id 已经回填到 DO 上，这里可以直接用。
            for (int i = 0; i < inserts.size(); i++) {
                ProductImportRow row = insertRows.get(i);
                productImageService.saveImportImages(inserts.get(i).getId(),
                        row.getImageUrls(), lookupGroupId(row, imageGroupIds));
            }
        }
        if (!updates.isEmpty()) {
            productMapper.updateBatch(updates, BATCH_SIZE);
            // 更新时只在「该产品还没有任何图」时才补写。
            // 不加这个判断的话，同一份文件重跑一次（导入是幂等的，客户一定会重跑）
            // 就会把每张图重复插一遍 —— 虽然有唯一索引兜底，但会整批报错回滚。
            for (int i = 0; i < updates.size(); i++) {
                Long productId = updates.get(i).getId();
                if (productsWithImages.contains(productId)) {
                    continue;
                }
                ProductImportRow row = updateRows.get(i);
                productImageService.saveImportImages(productId,
                        row.getImageUrls(), lookupGroupId(row, imageGroupIds));
            }
        }
        return new BatchStat(inserts.size(), updates.size());
    }

    /** 行上的「产品组」名 → 分组 id；没填或解析不到就是 null（图片不归类，不是错误） */
    private Long lookupGroupId(ProductImportRow row, Map<String, Long> imageGroupIds) {
        String name = row.getImageGroupName();
        if (name == null || name.isBlank() || imageGroupIds.isEmpty()) {
            return null;
        }
        return imageGroupIds.get(name.trim());
    }

    /**
     * 批次循环之前解析「产品组」列
     *
     * 只在有分组名时才查库；失败不影响导入主体 —— 图照样进库，只是 group_id 为空，
     * 客户之后还能在图片管理页手工归组。为了一个辅助字段让整份 1.2 万行的导入失败，
     * 优先级完全是反的。
     */
    private Map<String, Long> resolveImportGroups(List<PlannedRow> planned,
                                                  ProductImportExecuteRespVO resp) {
        Set<String> names = new LinkedHashSet<>();
        for (PlannedRow pr : planned) {
            String name = pr.getRow().getImageGroupName();
            if (name != null && !name.isBlank()) {
                names.add(name.trim());
            }
        }
        if (names.isEmpty()) {
            return Map.of();
        }
        try {
            Map<String, Long> resolved = productImageService.resolveGroupIds(names);
            resp.getTips().add("导入文件里有 " + names.size() + " 个图片分组名，"
                    + "已按名字归类；库中不存在的分组已自动建成一级分组");
            return resolved;
        } catch (Exception e) {
            log.warn("[resolveImportGroups] 图片分组解析失败，本次导入的图片暂不归类", e);
            resp.getTips().add("图片分组自动创建失败（" + rootMessage(e) + "），"
                    + "本次导入的图片不归类，可稍后在图片管理页手工归组");
            return Map.of();
        }
    }

    /**
     * 预先查一次「哪些待更新的产品已经有图」
     *
     * 必须提前批量查：放在批次循环里逐行查就是几千次查询；
     * 而这批数据明天就要跑（12,102 条），慢一点客户就以为卡死了。
     */
    private Set<Long> loadProductsWithImages(List<PlannedRow> planned) {
        List<Long> updateIds = new ArrayList<>();
        for (PlannedRow pr : planned) {
            if (pr.getTargetId() != null) {
                updateIds.add(pr.getTargetId());
            }
        }
        return productImageService.getProductIdsWithImage(updateIds);
    }

    // ==================== 判重与规划 ====================

    /**
     * 把库里的产品按三种键各建一张 Map
     *
     * 三级键必须互斥：一行按自己的键（barcode > model > name）只去对应的那张表里找，
     * 不能「barcode 找不到就再按 name 找一次」—— 那会让同一行既被判成新增又被判成更新。
     */
    private ProductIndex loadIndex() {
        ProductIndex index = new ProductIndex();
        // 必须按「本租户 + 公开」加载，不能用带租户拦截器的 selectList()：
        // 否则普通租户导出一份含公开产品的文件再导回来，那 3 个公开产品在索引里找不到，
        // 会被当成新产品再插一遍 —— 静默产生一套私有副本（导出 agent 联调时发现的）。
        Long tenantId = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId();
        List<ProductDO> exists = cn.iocoder.yudao.framework.tenant.core.util.TenantUtils.executeIgnore(() -> {
            cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<ProductDO> w =
                    new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<>();
            productMapper.withVisibleScope(w, tenantId, null);
            return productMapper.selectList(w);
        });
        for (ProductDO p : exists) {
            // 别人的公开产品：索引里要有（避免重复插入），但不能被本次导入改写
            if (!java.util.Objects.equals(p.getTenantId(), tenantId)) {
                index.foreignPublicIds.add(p.getId());
            }
            if (notBlank(p.getBarcode())) {
                index.byBarcode.putIfAbsent(ProductImportRow.normalize(p.getBarcode()), p.getId());
            }
            if (notBlank(p.getModel())) {
                index.byModel.putIfAbsent(ProductImportRow.normalize(p.getModel()), p.getId());
            }
            if (notBlank(p.getName())) {
                index.byName.putIfAbsent(ProductImportRow.normalize(p.getName()), p.getId());
            }
        }
        log.info("[loadIndex][库里已有 {} 条产品，条码索引 {} 条]", exists.size(), index.byBarcode.size());
        return index;
    }

    private List<PlannedRow> plan(List<ProductImportRow> rows, ProductIndex index,
                                  boolean updateExisting, ProductImportExecuteRespVO resp) {
        List<PlannedRow> planned = new ArrayList<>(rows.size());
        for (ProductImportRow row : rows) {
            Long targetId = index.find(row.key());
            if (targetId == null) {
                // 命中不了任何一个已有产品 → 新增。条码非空时这里是安全的：
                // 条码非空就意味着按条码查过，查不到才走到新增，不会撞 uk_prd_barcode
                planned.add(new PlannedRow(row, null));
                continue;
            }
            // 命中别人的公开产品：不能改，也不能当新增插一份（那就重复了）
            if (index.isForeignPublic(targetId)) {
                resp.setSkipped(resp.getSkipped() + 1);
                resp.addFailure(row.getRowNo(),
                        "这条是公共产品库的产品，不能通过导入修改；如需调整请联系平台");
                continue;
            }
            if (!updateExisting) {
                resp.setSkipped(resp.getSkipped() + 1);
                continue;
            }
            planned.add(new PlannedRow(row, targetId));
        }
        return planned;
    }

    /**
     * 同一份文件内的重复键
     *
     * 不去合并成一行，而是把「后出现的」判为失败并告知和第几行重复。
     * 理由：客户的文件里出现两条同条码不同价，本质是他自己的数据问题，
     * 静默取最后一条会让客户以为导成功了，实际上少了一条 SKU。
     *
     * 例外：勾了「合并重复行」时，mergeDuplicateRows 已经把重复行合掉了，
     * 走到这里的基本只剩「有解析错误、没参与合并」的行，重复报错仍然是合理的。
     */
    private void checkDuplicateInFile(ProductImportRow row, Map<String, Integer> seen) {
        if (row.hasError()) {
            return;
        }
        ProductImportRow.ImportKey key = row.key();
        String mapKey = key.getType().name() + '\u0000' + key.getValue();
        Integer firstRow = seen.get(mapKey);
        if (firstRow != null) {
            row.addError(keyLabel(key.getType()), key.getValue(),
                    "与第 " + firstRow + " 行的" + keyLabel(key.getType()) + "重复");
            return;
        }
        seen.put(mapKey, row.getRowNo());
    }

    private static String keyLabel(ProductImportRow.KeyType type) {
        switch (type) {
            case BARCODE:
                return "条码";
            case MODEL:
                return "型号";
            default:
                return "产品名称";
        }
    }

    // ==================== 合并重复行（可选开关） ====================

    /**
     * 把同一产品拆成多行的文件合并成一行（默认关闭）
     *
     * 典型场景：原系统导出「一个产品 3 张图占 3 行」，条码/型号/名称完全相同，
     * 只有图片那一列不同。不合并的话每行都被判「重复」→ 1.2 万条 SKU 会导不进来。
     *
     * 合并规则：
     *   - 按 ImportKey（条码 > 型号 > 名称，与幂等键完全一致）分组；
     *   - 图片取并集（去掉重复、保持首次出现顺序），第一张就是主图；
     *   - 其余字段「后者覆盖前者」，但**空值不覆盖**（后面那行没填的列不该把前面那行的值抹掉；
     *     cell() 已经把空串归一成 null，所以判断 null 就够了）；
     *   - 行号保留第一行的，报错时用户还是回到文件第一次出现的位置。
     *
     * 有解析错误的行不参与合并：它们的空值会盖到正常行上，把一份能导的文件搞坏。
     *
     * @return 合并后的列表（元素就是第一行对象本身，已被就地改写）
     */
    private List<ProductImportRow> mergeDuplicateRows(List<ProductImportRow> rows) {
        Map<String, ProductImportRow> firstByKey = new LinkedHashMap<>();
        List<ProductImportRow> merged = new ArrayList<>(rows.size());
        for (ProductImportRow row : rows) {
            if (row.hasError()) {
                merged.add(row);
                continue;
            }
            ProductImportRow.ImportKey key = row.key();
            String mapKey = key.getType().name() + '\u0000' + key.getValue();
            ProductImportRow first = firstByKey.get(mapKey);
            if (first == null) {
                firstByKey.put(mapKey, row);
                merged.add(row);
            } else {
                mergeRowInto(first, row);
            }
        }
        return merged;
    }

    /** 把 source 合并进 target（target 是文件里第一次出现的那行） */
    private void mergeRowInto(ProductImportRow target, ProductImportRow source) {
        // 图片并集，保序：客户在原系统里的排序就是他想要的顺序
        Set<String> urls = new LinkedHashSet<>(target.getImageUrls());
        urls.addAll(source.getImageUrls());
        target.setImageUrls(new ArrayList<>(urls));
        if (!target.getImageUrls().isEmpty()) {
            target.setImageUrl(target.getImageUrls().get(0));
        }

        // 其余字段：后者覆盖前者，空值不覆盖
        if (source.getName() != null) {
            target.setName(source.getName());
        }
        if (source.getModel() != null) {
            target.setModel(source.getModel());
        }
        if (source.getBarcode() != null) {
            target.setBarcode(source.getBarcode());
        }
        if (source.getUnit() != null) {
            target.setUnit(source.getUnit());
        }
        if (source.getCategoryName() != null) {
            target.setCategoryName(source.getCategoryName());
        }
        if (source.getBrandName() != null) {
            target.setBrandName(source.getBrandName());
        }
        if (source.getMarketPrice() != null) {
            target.setMarketPrice(source.getMarketPrice());
        }
        if (source.getCostPrice() != null) {
            target.setCostPrice(source.getCostPrice());
        }
        if (source.getMinRetailPrice() != null) {
            target.setMinRetailPrice(source.getMinRetailPrice());
        }
        if (source.getLevelBasePrice() != null) {
            target.setLevelBasePrice(source.getLevelBasePrice());
        }
        if (source.getInstallFee() != null) {
            target.setInstallFee(source.getInstallFee());
        }
        if (source.getDebugFee() != null) {
            target.setDebugFee(source.getDebugFee());
        }
        if (source.getEnableSn() != null) {
            target.setEnableSn(source.getEnableSn());
        }
        if (source.getEnableBatch() != null) {
            target.setEnableBatch(source.getEnableBatch());
        }
        if (source.getShowOnMap() != null) {
            target.setShowOnMap(source.getShowOnMap());
        }
        if (source.getAllowDiscount() != null) {
            target.setAllowDiscount(source.getAllowDiscount());
        }
        if (source.getCountSurcharge() != null) {
            target.setCountSurcharge(source.getCountSurcharge());
        }
        if (source.getStatus() != null) {
            target.setStatus(source.getStatus());
        }
        if (source.getCadIcon() != null) {
            target.setCadIcon(source.getCadIcon());
        }
        if (source.getIntro() != null) {
            target.setIntro(source.getIntro());
        }
        if (source.getBaseParam() != null) {
            target.setBaseParam(source.getBaseParam());
        }
        if (source.getWiringPlan() != null) {
            target.setWiringPlan(source.getWiringPlan());
        }
        if (source.getImageGroupName() != null) {
            target.setImageGroupName(source.getImageGroupName());
        }

        // 合并后图片超过单产品上限：大概率是「两个不同产品同名/同型号」被误合并，
        // 全收进去会把两个产品的图混在一起，只保留前 N 张并提醒用户核对。
        if (target.getImageUrls().size() > ProductImageService.MAX_IMAGES_PER_PRODUCT
                && !target.isImageWarningAdded()) {
            target.setImageWarningAdded(true);
            target.addWarning("imageUrls", target.getName(),
                    "产品「" + target.getName() + "」合并后有 " + target.getImageUrls().size()
                            + " 张图，超过单产品上限 " + ProductImageService.MAX_IMAGES_PER_PRODUCT
                            + " 张，可能是不同产品同名被误合并，请核对（本次只保留前 "
                            + ProductImageService.MAX_IMAGES_PER_PRODUCT + " 张）");
        }
    }

    /**
     * 把行级提醒整理进 tips
     *
     * 提醒不阻断导入，但要让人看见 —— 「合并后 34 张图」这种，用户如果不知道，
     * 就会以为 34 张都导进去了，实际只留了 20 张。
     */
    private void appendRowWarnings(List<ProductImportRow> rows, List<String> tips) {
        int total = 0;
        List<String> shown = new ArrayList<>();
        for (ProductImportRow row : rows) {
            for (ProductImportRow.FieldError warning : row.getWarnings()) {
                total++;
                if (shown.size() < MAX_WARNINGS) {
                    shown.add("第 " + row.getRowNo() + " 行：" + warning.getReason());
                }
            }
        }
        if (total == 0) {
            return;
        }
        tips.addAll(shown);
        if (total > shown.size()) {
            tips.add("另有 " + (total - shown.size()) + " 条提醒未显示");
        }
    }

    // ==================== 类别 / 品牌 ====================

    /**
     * 把表格里的类别名、品牌名换成 id；找不到的名称按需自动创建
     *
     * 自动创建的 sort 取当前最大值 +1，status 0（启用），parentId 0（顶级）——
     * 原系统导出的类别都是平铺的，硬套两级树反而会让客户找不到东西。
     */
    private void resolveDimensions(List<ProductImportRow> rows, boolean autoCreate, ProductImportExecuteRespVO resp) {
        if (rows.isEmpty()) {
            return;
        }
        List<CategoryDO> categories = categoryMapper.selectList();
        // key 用【规范化的全路径】（如 "智能控制>总线产品"），不是纯名字 ——
        // 原系统的类别是多级树，不同父级下可能有同名子类（"灯光>灯带" 与 "楼梯>灯带"），
        // 只按名字建映射会把它们混成一个。
        Map<String, Long> catMap = new HashMap<>();
        int catMaxSort = 0;
        Map<Long, CategoryDO> catById = new HashMap<>();
        for (CategoryDO c : categories) {
            catById.put(c.getId(), c);
            if (c.getSort() != null) {
                catMaxSort = Math.max(catMaxSort, c.getSort());
            }
        }
        for (CategoryDO c : categories) {
            String path = buildCategoryPath(c, catById);
            if (path != null) {
                catMap.putIfAbsent(ProductImportRow.normalize(path), c.getId());
            }
        }
        List<BrandDO> brands = brandMapper.selectList();
        Map<String, Long> brandMap = new HashMap<>();
        int brandMaxSort = 0;
        for (BrandDO b : brands) {
            if (b.getName() != null) {
                brandMap.putIfAbsent(ProductImportRow.normalize(b.getName()), b.getId());
            }
            if (b.getSort() != null) {
                brandMaxSort = Math.max(brandMaxSort, b.getSort());
            }
        }

        // 收集缺失项（去重后建）：10 万行里可能只有几十个类别
        Set<String> missingCats = new LinkedHashSet<>();
        Set<String> missingBrands = new LinkedHashSet<>();
        for (ProductImportRow row : rows) {
            if (notBlank(row.getCategoryName())) {
                String k = ProductImportRow.normalize(row.getCategoryName().trim());
                if (!catMap.containsKey(k)) {
                    missingCats.add(row.getCategoryName().trim());
                }
            }
            if (notBlank(row.getBrandName())) {
                String k = ProductImportRow.normalize(row.getBrandName());
                if (!brandMap.containsKey(k)) {
                    missingBrands.add(row.getBrandName().trim());
                }
            }
        }

        if (!autoCreate) {
            markMissingAsFailed(rows, catMap, brandMap);
            return;
        }

        if (!missingCats.isEmpty()) {
            // 按层级数量升序：父级必须先建，子级才能拿到 parentId。
            // 一级路径（无 ">"）排最前，"A>B" 其次，"A>B>C" 最后。
            List<String> ordered = new ArrayList<>(missingCats);
            ordered.sort(Comparator.comparingInt(p -> p.split(">").length));

            final int sortStart = catMaxSort;
            int created = 0;
            for (String fullPath : ordered) {
                String[] segs = fullPath.split(">");
                Long parentId = 0L;
                StringBuilder acc = new StringBuilder();
                for (String raw : segs) {
                    String seg = raw.trim();
                    if (seg.isEmpty()) {
                        continue;
                    }
                    if (acc.length() > 0) {
                        acc.append('>');
                    }
                    acc.append(seg);
                    String key = ProductImportRow.normalize(acc.toString());
                    Long exist = catMap.get(key);
                    if (exist != null) {
                        parentId = exist;
                        continue;
                    }
                    CategoryDO c = new CategoryDO();
                    c.setParentId(parentId);
                    c.setName(seg);
                    c.setSort(sortStart + (++created));
                    c.setStatus(0);
                    categoryMapper.insert(c);
                    catMap.put(key, c.getId());
                    parentId = c.getId();
                }
            }
            resp.getTips().add("自动创建了 " + created + " 个产品类别（按 " + missingCats.size() + " 条路径逐级建）");
            log.info("[resolveDimensions][自动创建类别 {} 个，路径 {} 条]", created, missingCats.size());
        }
        if (!missingBrands.isEmpty()) {
            final int sortStart = brandMaxSort;
            List<BrandDO> newBrands = new ArrayList<>(missingBrands.size());
            int i = 0;
            for (String name : missingBrands) {
                BrandDO b = new BrandDO();
                b.setName(name);
                b.setSort(sortStart + (++i));
                b.setStatus(0);
                newBrands.add(b);
            }
            transactionTemplate.executeWithoutResult(status -> brandMapper.insertBatch(newBrands, 200));
            newBrands.forEach(b -> brandMap.putIfAbsent(ProductImportRow.normalize(b.getName()), b.getId()));
            resp.getTips().add("自动创建了 " + newBrands.size() + " 个品牌：" + String.join("、", missingBrands));
            log.info("[resolveDimensions][自动创建品牌 {}]", missingBrands);
        }

        for (ProductImportRow row : rows) {
            if (notBlank(row.getCategoryName())) {
                row.setCategoryId(catMap.get(ProductImportRow.normalize(row.getCategoryName().trim())));
            }
            if (notBlank(row.getBrandName())) {
                row.setBrandId(brandMap.get(ProductImportRow.normalize(row.getBrandName())));
            }
        }
    }

    /**
     * 从分类行回溯出「全路径」，如 "智能控制>总线产品"。
     * 只按名字建映射会让不同父级下的同名子类混成一个，所以 key 必须是路径。
     */
    private String buildCategoryPath(CategoryDO c, Map<Long, CategoryDO> byId) {
        if (c.getName() == null) {
            return null;
        }
        Deque<String> segs = new ArrayDeque<>();
        CategoryDO cur = c;
        int guard = 0;
        while (cur != null && guard++ < 20) {
            if (cur.getName() != null) {
                segs.addFirst(cur.getName());
            }
            Long pid = cur.getParentId();
            if (pid == null || pid == 0L) {
                break;
            }
            cur = byId.get(pid);
        }
        return String.join(">", segs);
    }


    private void markMissingAsFailed(List<ProductImportRow> rows, Map<String, Long> catMap, Map<String, Long> brandMap) {
        for (ProductImportRow row : rows) {
            if (notBlank(row.getCategoryName())
                    && !catMap.containsKey(ProductImportRow.normalize(row.getCategoryName()))) {
                row.addError("categoryName", row.getCategoryName(),
                        "类别「" + row.getCategoryName() + "」不存在（本次不允许自动创建）");
            }
            if (notBlank(row.getBrandName())
                    && !brandMap.containsKey(ProductImportRow.normalize(row.getBrandName()))) {
                row.addError("brandName", row.getBrandName(),
                        "品牌「" + row.getBrandName() + "」不存在（本次不允许自动创建）");
            }
            if (notBlank(row.getCategoryName())) {
                row.setCategoryId(catMap.get(ProductImportRow.normalize(row.getCategoryName())));
            }
            if (notBlank(row.getBrandName())) {
                row.setBrandId(brandMap.get(ProductImportRow.normalize(row.getBrandName())));
            }
        }
    }

    // ==================== 行 → DO ====================

    /**
     * 把 Excel 里的「可见范围」单元格解析成 1/2。
     *
     * 认中文（公开/私有）和数字（1/2）；认不出返回 null（不报错）——
     * 表头写了这列但值是「-」或空时，按批次口径处理，不该因此让整行失败。
     */
    private Integer parseScope(String value) {
        if (!notBlank(value)) {
            return null;
        }
        String v = value.trim();
        if ("公开".equals(v) || "2".equals(v) || "公共".equals(v) || "公用".equals(v)) {
            return 2;
        }
        if ("私有".equals(v) || "1".equals(v) || "本租户".equals(v) || "私有库".equals(v)) {
            return 1;
        }
        return null;
    }

    /** 本次导入要写入的可见范围；非平台租户一律私有 */
    private int resolveScope(Integer scope) {
        Long tenantId = cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getTenantId();
        boolean platformTenant = Long.valueOf(1L).equals(tenantId);
        if (!platformTenant) {
            return 1;   // 普通租户导进来的产品只能是自己的，不能塞进公共库
        }
        return Integer.valueOf(2).equals(scope) ? 2 : 1;
    }

    private ProductDO toInsertDO(ProductImportRow row, int batchScope) {
        ProductDO p = new ProductDO();
        // 行的「可见范围」优先，没有则用批次口径；resolveScope 再裁决一次安全
        // （非平台租户即使 Excel 写了「公开」也强制 1）
        p.setScope(resolveScope(row.getScope() != null ? row.getScope() : batchScope));
        p.setName(row.getName());
        p.setModel(row.getModel());
        p.setBarcode(row.getBarcode());
        String[] pinyin = ProductPinyinUtils.parse(row.getName());
        p.setPinyin(pinyin[0]);
        p.setPinyinAbbr(pinyin[1]);
        p.setCategoryId(row.getCategoryId());
        p.setBrandId(row.getBrandId());
        p.setUnit(notBlank(row.getUnit()) ? row.getUnit() : "个");
        p.setMarketPrice(row.getMarketPrice() != null ? row.getMarketPrice() : BigDecimal.ZERO);
        p.setCostPrice(row.getCostPrice() != null ? row.getCostPrice() : BigDecimal.ZERO);
        p.setMinRetailPrice(row.getMinRetailPrice());
        p.setLevelBasePrice(row.getLevelBasePrice());
        p.setInstallFee(row.getInstallFee());
        p.setDebugFee(row.getDebugFee());
        p.setEnableSn(row.getEnableSn());
        p.setEnableBatch(row.getEnableBatch());
        p.setShowOnMap(row.getShowOnMap());
        p.setAllowDiscount(row.getAllowDiscount());
        p.setCountSurcharge(row.getCountSurcharge());
        p.setImageUrl(row.getImageUrl());
        p.setCadIcon(row.getCadIcon());
        p.setIntro(row.getIntro());
        p.setBaseParam(row.getBaseParam());
        p.setWiringPlan(row.getWiringPlan());
        p.setStatus(row.getStatus());
        applyDefaults(p);
        return p;
    }

    /**
     * 更新用 DO：只填本行真有值的字段
     *
     * MyBatis-Plus 的 updateById / updateBatchById 会忽略 null 字段，
     * 所以「表格里没这一列」或「这一格是空的」都不会把库里已有的类别、品牌、开关清掉。
     */
    private ProductDO toUpdateDO(ProductImportRow row, Long id) {
        ProductDO p = new ProductDO();
        p.setId(id);
        p.setName(row.getName());
        p.setModel(row.getModel());
        p.setBarcode(row.getBarcode());
        String[] pinyin = ProductPinyinUtils.parse(row.getName());
        p.setPinyin(pinyin[0]);
        p.setPinyinAbbr(pinyin[1]);
        p.setCategoryId(row.getCategoryId());
        p.setBrandId(row.getBrandId());
        p.setUnit(row.getUnit());
        p.setMarketPrice(row.getMarketPrice());
        p.setCostPrice(row.getCostPrice());
        p.setMinRetailPrice(row.getMinRetailPrice());
        p.setLevelBasePrice(row.getLevelBasePrice());
        p.setInstallFee(row.getInstallFee());
        p.setDebugFee(row.getDebugFee());
        p.setEnableSn(row.getEnableSn());
        p.setEnableBatch(row.getEnableBatch());
        p.setShowOnMap(row.getShowOnMap());
        p.setAllowDiscount(row.getAllowDiscount());
        p.setCountSurcharge(row.getCountSurcharge());
        p.setImageUrl(row.getImageUrl());
        p.setCadIcon(row.getCadIcon());
        p.setIntro(row.getIntro());
        p.setBaseParam(row.getBaseParam());
        p.setWiringPlan(row.getWiringPlan());
        p.setStatus(row.getStatus());
        return p;
    }

    /** 与 ProductServiceImpl.applyDefaults 保持一致（那边是 private，这里不能复用） */
    private void applyDefaults(ProductDO p) {
        if (p.getStatus() == null) {
            p.setStatus(0);
        }
        if (p.getShowOnMap() == null) {
            p.setShowOnMap(true);
        }
        if (p.getAllowDiscount() == null) {
            p.setAllowDiscount(true);
        }
        if (p.getCountSurcharge() == null) {
            p.setCountSurcharge(true);
        }
        if (p.getEnableSn() == null) {
            p.setEnableSn(false);
        }
        if (p.getEnableBatch() == null) {
            p.setEnableBatch(false);
        }
        if (p.getIsCommon() == null) {
            p.setIsCommon(false);
        }
        if (p.getIsPackage() == null) {
            p.setIsPackage(false);
        }
        if (p.getMultiAttr() == null) {
            p.setMultiAttr(false);
        }
        if (!notBlank(p.getUnit())) {
            p.setUnit("个");
        }
    }

    // ==================== 读文件 ====================

    /**
     * 读成「表头 + 行」的统一结构
     *
     * 为什么不用 ExcelUtils.read(file)：那个方法要求传一个固定表头的 Java 类，
     * 列顺序写死在注解里；而这里要按「客户文件里到底有哪些列名」动态建映射，
     * 所以只能在 ExcelUtils 下面一层直接用 Fesod（同一个库，不是另起一套）。
     */
    private SheetData readSheet(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw fileError("请选择要导入的文件");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw fileError("读取上传文件失败：" + e.getMessage());
        }
        if (!isCsv(file.getOriginalFilename(), bytes) && !isExcel(bytes)) {
            throw fileError("只支持 .xlsx / .xls / .csv。如果文件是 .xlsm 或 WPS 的 .et，请另存为 xlsx 再上传");
        }
        List<Map<Integer, String>> raw = isExcel(bytes) ? readExcel(bytes) : readCsv(bytes);
        if (raw.isEmpty()) {
            throw fileError("文件里没有任何内容");
        }
        int headerIndex = detectHeaderRow(raw);
        if (headerIndex < 0) {
            throw fileError("没找到表头行。请确认第 1-10 行里有一行是列名，或先下载导入模板对照一下");
        }
        List<String> headers = new ArrayList<>();
        Map<Integer, String> headerRow = raw.get(headerIndex);
        int maxIndex = -1;
        for (Integer idx : headerRow.keySet()) {
            maxIndex = Math.max(maxIndex, idx);
        }
        for (int i = 0; i <= maxIndex; i++) {
            headers.add(headerRow.getOrDefault(i, ""));
        }
        SheetData data = new SheetData();
        data.headers = headers;
        data.rows = new ArrayList<>(raw.size());
        data.rowNos = new ArrayList<>(raw.size());
        for (int i = headerIndex + 1; i < raw.size(); i++) {
            Map<Integer, String> row = raw.get(i);
            if (isEmptyRow(row)) {
                continue;
            }
            data.rows.add(row);
            data.rowNos.add(i + 1);  // Excel 行号从 1 开始
        }
        return data;
    }

    private List<Map<Integer, String>> readExcel(byte[] bytes) {
        try (ByteArrayInputStream in = new ByteArrayInputStream(bytes)) {
            // headRowNumber(0)：不要把第 1 行当表头吞掉，表头行我们自己识别（可能不在第 1 行）
            List<Map<Integer, String>> rows = FesodSheet.read(in)
                    .headRowNumber(0)
                    .autoCloseStream(false)
                    .sheet()
                    .doReadSync();
            return rows == null ? new ArrayList<>() : rows;
        } catch (Exception e) {
            throw fileError("解析 Excel 失败：" + e.getMessage()
                    + "。建议用 Excel 打开后「另存为 xlsx」再试一次");
        }
    }

    private List<Map<Integer, String>> readCsv(byte[] bytes) {
        String text = decode(bytes);
        // skipEmptyRows=false / disableComment()：默认配置会吞掉空行和以 # 开头的行，
        // 吞掉之后行号就和用户在 Excel 里看到的对不上，报错指错行比不报还糟
        CsvReadConfig config = CsvReadConfig.defaultConfig();
        config.setSkipEmptyRows(false);
        config.disableComment();
        CsvData data = CsvUtil.getReader(new StringReader(text), config).read();
        List<CsvRow> rows = data.getRows();
        List<Map<Integer, String>> result = new ArrayList<>(rows.size());
        for (CsvRow row : rows) {
            Map<Integer, String> map = new LinkedHashMap<>();
            for (int i = 0; i < row.size(); i++) {
                map.put(i, row.get(i));
            }
            result.add(map);
        }
        return result;
    }

    /**
     * 编码判定：BOM → UTF-8；否则严格试 UTF-8，失败退 GBK
     *
     * 客户在 Windows 上「另存为 CSV」默认是 GBK，直接用 UTF-8 读会把中文读成问号，
     * 而且这种乱码不会有任何异常，只在导入后才发现「产品名全是锟斤拷」。
     */
    private static String decode(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            try {
                return new String(bytes, Charset.forName("GBK"));
            } catch (Exception ignored) {
                return new String(bytes, StandardCharsets.UTF_8);
            }
        }
    }

    private static boolean isCsv(String filename, byte[] bytes) {
        if (filename != null) {
            String lower = filename.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".csv") || lower.endsWith(".txt")) {
                return true;
            }
        }
        return !isExcel(bytes);
    }

    /** xlsx 是 zip（PK），xls 是 OLE（D0CF11E0） */
    private static boolean isExcel(byte[] bytes) {
        if (bytes.length >= 4 && (bytes[0] & 0xFF) == 0x50 && (bytes[1] & 0xFF) == 0x4B) {
            return true;
        }
        return bytes.length >= 4 && (bytes[0] & 0xFF) == 0xD0 && (bytes[1] & 0xFF) == 0xCF
                && (bytes[2] & 0xFF) == 0x11 && (bytes[3] & 0xFF) == 0xE0;
    }

    /**
     * 表头探测：前 10 行里「能对上别名的列数」最多的那一行就是表头
     *
     * 原系统导出经常在第 1 行放「XX公司产品清单」这种标题，硬认第 1 行会一行都识别不出来。
     */
    private int detectHeaderRow(List<Map<Integer, String>> rows) {
        int best = -1;
        int bestHits = 0;
        int limit = Math.min(rows.size(), HEADER_SCAN_ROWS);
        for (int i = 0; i < limit; i++) {
            int hits = 0;
            boolean hasName = false;
            for (String cell : rows.get(i).values()) {
                String field = HEADER_TO_FIELD.get(normalizeHeader(cell));
                if (field != null) {
                    hits++;
                    if ("name".equals(field)) {
                        hasName = true;
                    }
                }
            }
            // 必须有「产品名称」这一列，否则宁可报错也不猜
            if (hasName && hits > bestHits) {
                bestHits = hits;
                best = i;
            }
        }
        return best;
    }

    private Map<String, Integer> mapColumns(SheetData sheet) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < sheet.headers.size(); i++) {
            String field = HEADER_TO_FIELD.get(normalizeHeader(sheet.headers.get(i)));
            if (field != null) {
                columns.putIfAbsent(field, i);
            }
        }
        if (!columns.containsKey("name")) {
            throw fileError("表头里没有「产品名称」列（可写成：产品名称/名称/品名/商品名称/产品名）");
        }
        return columns;
    }

    private void buildColumnReport(List<String> headers, Map<String, Integer> columns, ProductImportPrecheckRespVO resp) {
        for (String header : headers) {
            if (!notBlank(header)) {
                continue;
            }
            String field = HEADER_TO_FIELD.get(normalizeHeader(header));
            if (field != null) {
                resp.getRecognizedColumns().add(header.trim() + ": " + field);
            } else {
                resp.getUnrecognizedColumns().add(header.trim());
            }
        }
        if (columns.size() <= 1) {
            resp.getTips().add("只识别出「产品名称」一列，其余列名和模板不一致，会全部被忽略，请先核对表头");
        }
        if (!resp.getUnrecognizedColumns().isEmpty()) {
            resp.getTips().add("未识别的列会被忽略（不会报错）：" + String.join("、", resp.getUnrecognizedColumns())
                    + "。如需导入请改列名或告诉我们加别名");
        }
    }

    // ==================== 解析单行 ====================

    private List<ProductImportRow> parseRows(SheetData sheet, Map<String, Integer> columns) {
        List<ProductImportRow> rows = new ArrayList<>(sheet.rows.size());
        for (int i = 0; i < sheet.rows.size(); i++) {
            ProductImportRow row = parseRow(sheet.rowNos.get(i), sheet.rows.get(i), columns);
            rows.add(row);
        }
        return rows;
    }

    private ProductImportRow parseRow(int rowNo, Map<Integer, String> raw, Map<String, Integer> columns) {
        ProductImportRow row = new ProductImportRow();
        row.setRowNo(rowNo);

        // ---- 文本字段 ----
        String name = cell(raw, columns, "name");
        if (!notBlank(name)) {
            row.addError("name", name == null ? "" : name, "产品名称不能为空");
        } else {
            checkLength(row, "name", "产品名称", name, NAME_MAX);
        }
        row.setName(name);

        row.setModel(cell(raw, columns, "model"));
        checkLength(row, "model", "型号", row.getModel(), MODEL_MAX);
        row.setBarcode(cell(raw, columns, "barcode"));
        checkLength(row, "barcode", "条码", row.getBarcode(), BARCODE_MAX);
        row.setUnit(cell(raw, columns, "unit"));
        checkLength(row, "unit", "单位", row.getUnit(), UNIT_MAX);
        row.setCategoryName(cell(raw, columns, "categoryName"));
        row.setBrandName(cell(raw, columns, "brandName"));

        // ---- 价格（必填：市场价；成本价空 → 0）----
        row.setMarketPrice(parseMoney(row, "marketPrice", "市场价",
                cell(raw, columns, "marketPrice"), true));
        row.setCostPrice(parseMoney(row, "costPrice", "成本价",
                cell(raw, columns, "costPrice"), false));
        row.setMinRetailPrice(parseMoney(row, "minRetailPrice", "最低零售价",
                cell(raw, columns, "minRetailPrice"), false));
        row.setLevelBasePrice(parseMoney(row, "levelBasePrice", "等级底价",
                cell(raw, columns, "levelBasePrice"), false));
        row.setInstallFee(parseMoney(row, "installFee", "安装费",
                cell(raw, columns, "installFee"), false));
        row.setDebugFee(parseMoney(row, "debugFee", "调试费",
                cell(raw, columns, "debugFee"), false));

        // ---- 可见范围（导出多出来的列；空 → 用批次口径）----
        row.setScope(parseScope(cell(raw, columns, "scope")));

        // ---- 价格三条硬校验（和表单保存同一份规则）----
        // 放在解析层而不是落库层：预检就能看见，不用等导到一半才发现
        // 一行「成本 800 / 最低零售 500 / 市场价 1000」。失败会带 rowNo。
        cn.iocoder.yudao.framework.common.exception.ErrorCode priceViolated =
                ProductPriceValidator.violate(row.getCostPrice(), row.getMarketPrice(), row.getMinRetailPrice());
        if (priceViolated != null) {
            row.addError("price", "", priceViolated.getMsg());
        }

        // ---- 开关 ----
        row.setEnableSn(parseBool(row, "enableSn", "序列号管理", cell(raw, columns, "enableSn")));
        row.setEnableBatch(parseBool(row, "enableBatch", "批次号管理", cell(raw, columns, "enableBatch")));
        row.setShowOnMap(parseBool(row, "showOnMap", "点位图显示", cell(raw, columns, "showOnMap")));
        row.setAllowDiscount(parseBool(row, "allowDiscount", "参与打折", cell(raw, columns, "allowDiscount")));
        row.setCountSurcharge(parseBool(row, "countSurcharge", "统计附加费", cell(raw, columns, "countSurcharge")));
        row.setStatus(parseStatus(row, cell(raw, columns, "status")));

        // ---- 长文本与图片 ----
        row.setImageUrl(cell(raw, columns, "imageUrl"));
        checkLength(row, "imageUrl", "图片地址", row.getImageUrl(), URL_MAX);
        if (notBlank(row.getImageUrl())) {
            String url = row.getImageUrl().toLowerCase(Locale.ROOT);
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                // 本系统只存图片地址不搬文件，本地路径（C:\pic\a.jpg）导进来必然是坏链
                row.addError("imageUrl", row.getImageUrl(), "图片必须是以 http:// 或 https:// 开头的地址");
            }
        }
        // ---- 多图（「图片（多张）」列）----
        // 单图列与多图列合并成一份「该产品的全部图」：单图列排第一（客户手工挑的主图优先），
        // 多图列去重后跟在后。合并完把第一张回写 imageUrl，保证
        // 「prd_product.image_url == image_type=1 的那条记录」这条不变式在导入路径上也成立。
        row.setImageUrls(mergeImageUrls(row.getImageUrl(), parseImageUrls(row, cell(raw, columns, "imageUrls"))));
        if (!row.getImageUrls().isEmpty()) {
            row.setImageUrl(row.getImageUrls().get(0));
        }
        // ---- 图片分组（「产品组」列）----
        row.setImageGroupName(cell(raw, columns, "imageGroup"));
        checkLength(row, "imageGroup", "图片分组", row.getImageGroupName(), 64);
        row.setCadIcon(cell(raw, columns, "cadIcon"));
        checkLength(row, "cadIcon", "CAD 图标", row.getCadIcon(), URL_MAX);
        row.setIntro(cell(raw, columns, "intro"));
        row.setBaseParam(cell(raw, columns, "baseParam"));
        row.setWiringPlan(cell(raw, columns, "wiringPlan"));
        return row;
    }

    /**
     * 金额解析：容忍客户 Excel 里的各种写法
     *
     * 1,280.00 / ￥1280 / 1280元 / ¥ 1280.00 → 1280.00
     * 「面议」「待定」不猜成 0，直接报错：猜成 0 会让报价系统按 0 元出单。
     */
    private BigDecimal parseMoney(ProductImportRow row, String field, String label, String raw, boolean required) {
        if (!notBlank(raw)) {
            if (required) {
                row.addError(field, "", label + "不能为空");
            }
            return null;
        }
        String original = raw.trim();
        String cleaned = original.replace(",", "").replace("，", "")
                .replace("￥", "").replace("¥", "").replace("$", "")
                .replace("元", "").replace("\u00A0", "").replace(" ", "").replace("\u3000", "")
                .trim();
        if (cleaned.isEmpty()) {
            row.addError(field, original, label + "必须是数字");
            return null;
        }
        BigDecimal value;
        try {
            value = new BigDecimal(cleaned);
        } catch (NumberFormatException e) {
            row.addError(field, original, label + "必须是数字");
            return null;
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            row.addError(field, original, label + "不能为负数");
            return null;
        }
        if (value.compareTo(MAX_MONEY) > 0) {
            row.addError(field, original, label + "超过上限 " + MAX_MONEY.toPlainString());
            return null;
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private Boolean parseBool(ProductImportRow row, String field, String label, String raw) {
        if (!notBlank(raw)) {
            return null;   // 空 = 用默认值，不算错
        }
        String v = raw.trim().toUpperCase(Locale.ROOT);
        switch (v) {
            case "是":
            case "Y":
            case "YES":
            case "TRUE":
            case "1":
                return Boolean.TRUE;
            case "否":
            case "N":
            case "NO":
            case "FALSE":
            case "0":
                return Boolean.FALSE;
            default:
                row.addError(field, raw, label + "只能填 是/否（也支持 Y/N、true/false、1/0）");
                return null;
        }
    }

    /** 状态列：0 正常 / 1 失效。「是否启用」这种问法要把「是」翻成 0（正常） */
    private Integer parseStatus(ProductImportRow row, String raw) {
        if (!notBlank(raw)) {
            return null;
        }
        String v = raw.trim();
        switch (v.toUpperCase(Locale.ROOT)) {
            case "0":
            case "是":
            case "启用":
            case "正常":
            case "上架":
                return 0;
            case "1":
            case "否":
            case "停用":
            case "失效":
            case "下架":
                return 1;
            default:
                row.addError("status", raw, "状态只能填 0/1，或 启用/停用");
                return null;
        }
    }

    private void checkLength(ProductImportRow row, String field, String label, String value, int max) {
        if (value != null && value.length() > max) {
            row.addError(field, abbreviate(value), label + "长度不能超过 " + max + " 个字符（当前 " + value.length() + "）");
        }
    }

    /**
     * 解析「图片（多张）」列
     *
     * 分隔符只认竖线（含全角）和换行，不认逗号：
     * 原系统的图片 URL 常带查询串（?w=800&h=600 之类），里面本来就有逗号，
     * 拿逗号当分隔符会把一个地址拆成两个坏地址。
     * 分号也认（此前补充）：中文 Excel 另存 CSV 时常用分号分隔多值，
     * 而 URL 里出现裸分号的概率极低（矩阵参数那种写法原系统不会产生）。
     *
     * 单条地址不合法时的处理是「跳过这一条，不废掉整行」：
     * 一个产品挂了 5 张图，第 3 张是本地路径，正确的做法是导入产品 + 4 张图，
     * 而不是让这个 SKU 整个导不进来（明天要搬 12,102 条，这种整行拒绝会积少成多）。
     * 但如果整列都是坏地址，就是客户填错了，这时候要报错 —— 否则他会以为图导进来了。
     */
    private List<String> parseImageUrls(ProductImportRow row, String raw) {
        List<String> urls = new ArrayList<>();
        if (!notBlank(raw)) {
            return urls;
        }
        int total = 0;
        for (String part : raw.split("[|｜;；\r\n]+")) {
            String url = part.trim();
            if (url.isEmpty()) {
                continue;
            }
            total++;
            if (url.length() > IMAGE_URL_MAX) {
                continue;
            }
            String lower = url.toLowerCase(Locale.ROOT);
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                continue;
            }
            if (!urls.contains(url)) {
                urls.add(url);
            }
        }
        if (total > 0 && urls.isEmpty()) {
            row.addError("imageUrls", abbreviate(raw),
                    "「图片（多张）」里的地址都不是 http:// 或 https:// 开头，请检查是不是填了本地路径");
        }
        return urls;
    }

    /**
     * 单图列 + 多图列 → 该产品的完整图片列表（第一张即主图）
     *
     * 为什么单图列排第一：客户在「图片」列里填的通常是他自己挑好的主图，
     * 多图列是从原系统整包导出的顺序。两列冲突时以单图列为准更符合直觉。
     * 单图列里的地址已经过 checkLength / http 校验，这里只挡「超过图片表列宽」这一种。
     */
    private List<String> mergeImageUrls(String singleUrl, List<String> multiUrls) {
        List<String> result = new ArrayList<>();
        if (notBlank(singleUrl) && singleUrl.length() <= IMAGE_URL_MAX
                && singleUrl.toLowerCase(Locale.ROOT).startsWith("http")) {
            result.add(singleUrl);
        }
        for (String url : multiUrls) {
            if (!result.contains(url)) {
                result.add(url);
            }
        }
        return result;
    }

    // ==================== 小工具 ====================

    private static String cell(Map<Integer, String> raw, Map<String, Integer> columns, String field) {
        Integer idx = columns.get(field);
        if (idx == null) {
            return null;
        }
        String v = raw.get(idx);
        if (v == null) {
            return null;
        }
        String trimmed = v.replace("\u3000", " ").trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 表头归一化：去 BOM、去全角空格、去所有空白、去星号、去纯单位括号、转小写
     *
     * 括号的处理是折中：「市场价（元）」去掉单位后能认出市场价；
     * 但「成本价（含税）」这种括号里有语义的**故意不认** ——
     * 含税成本和不含税成本是两个数，猜错了比不认更糟。
     * 所以只剥掉纯计量单位的括号，其余保留原样（会落进 unrecognizedColumns 让人自己判断）。
     */
    private static String normalizeHeader(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace("\uFEFF", "").replace("\u3000", " ").replace("\u00A0", " ");
        t = t.replaceAll("\\s+", "").replace("*", "").replace("＊", "");
        // 只剥纯单位：元 / 圆 / 块 / 人民币 / RMB / CNY / ¥
        t = t.replaceAll("[（(]\\s*(元|圆|块|人民币|rmb|cny|¥|\\$)\\s*[)）]", "");
        return t.toLowerCase(Locale.ROOT);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static boolean isEmptyRow(Map<Integer, String> row) {
        for (String v : row.values()) {
            if (notBlank(v)) {
                return false;
            }
        }
        return true;
    }

    private static String abbreviate(String s) {
        return s.length() <= 60 ? s : s.substring(0, 60) + "…";
    }

    private static Map<String, Object> sampleOf(ProductImportRow row) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("row", row.getRowNo());
        m.put("name", row.getName());
        m.put("model", row.getModel());
        m.put("barcode", row.getBarcode());
        m.put("categoryName", row.getCategoryName());
        m.put("brandName", row.getBrandName());
        m.put("unit", row.getUnit());
        m.put("marketPrice", row.getMarketPrice());
        m.put("costPrice", row.getCostPrice());
        m.put("imageUrl", row.getImageUrl());
        // 预检界面上让客户一眼看到「这一行带了几张图」，多图列填错时最容易在这里发现
        m.put("imageCount", row.getImageUrls().size());
        return m;
    }

    private static String joinReasons(ProductImportRow row) {
        StringBuilder sb = new StringBuilder();
        for (ProductImportRow.FieldError e : row.getErrors()) {
            if (sb.length() > 0) {
                sb.append("；");
            }
            sb.append(e.getReason());
        }
        return sb.toString();
    }

    private static ServiceException fileError(String message) {
        return new ServiceException(ERR_FILE_INVALID, message);
    }

    private static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        String msg = cur.getMessage();
        return msg == null ? cur.getClass().getSimpleName() : abbreviate(msg.replace('\n', ' '));
    }

    // ==================== 内部结构 ====================

    /** 从文件读出来的「表头 + 数据行」，rowNos 与 rows 一一对应 */
    private static class SheetData {
        List<String> headers;
        List<Map<Integer, String>> rows;
        List<Integer> rowNos;
    }

    /** 已规划好的一行：targetId 为空表示新增，不为空表示更新该 id */
    @Data
    @AllArgsConstructor
    private static class PlannedRow {
        private ProductImportRow row;
        private Long targetId;
    }

    @Data
    @AllArgsConstructor
    private static class BatchStat {
        private int inserted;
        private int updated;
    }

    /**
     * 三级幂等索引
     *
     * 三张表各存各的，查找时按行的键类型只查一张 —— 这是「互斥」的落点。
     * 同一份文件内的重复在 checkDuplicateInFile 里已经拦掉了，所以这里不需要再考虑
     * 「本批次刚插入的数据还没进索引」的问题。
     */
    private static class ProductIndex {
        private final Map<String, Long> byBarcode = new HashMap<>();
        private final Map<String, Long> byModel = new HashMap<>();
        private final Map<String, Long> byName = new HashMap<>();
        /** 属于别的租户的公开产品 id：可以在索引里匹配到，但禁止通过导入改写 */
        private final Set<Long> foreignPublicIds = new HashSet<>();

        boolean isForeignPublic(Long id) {
            return id != null && foreignPublicIds.contains(id);
        }

        Long find(ProductImportRow.ImportKey key) {
            switch (key.getType()) {
                case BARCODE:
                    return byBarcode.get(key.getValue());
                case MODEL:
                    return byModel.get(key.getValue());
                default:
                    return byName.get(key.getValue());
            }
        }
    }
}
