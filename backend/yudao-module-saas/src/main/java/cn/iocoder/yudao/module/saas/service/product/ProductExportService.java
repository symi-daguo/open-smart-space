/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.hutool.core.bean.BeanUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.BrandDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CategoryDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.mysql.product.SaasBrandMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.CategoryMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 产品库导出（CSV）
 *
 * 这个类的唯一验收标准是「导出的文件能原样再导入回去」（round-trip）——
 * 客户拿它做批量改价、批量改类别再传回来，所以格式不是随便定的：
 *   1. 列顺序、列名必须和 ProductImportService 的模板对齐（否则表头认不出来）；
 *   2. 类别/品牌写名称不写 id（id 是各租户自增的，导到别的库必然对不上）；
 *   3. 价格写纯数字（1280.00），不能带千分位和货币符号 —— 虽然导入侧能洗，
 *      但带着符号在 Excel 里会变成文本，客户一改就全列错位；
 *   4. 必须带 UTF-8 BOM，否则客户双击打开中文全是乱码，这是最常被投诉的一条。
 *
 * 为什么流式写而不是拼一个 StringBuilder：
 * 5 万行 × 平均 200 字节 ≈ 10MB 字符 + 同样大小的最终 String，
 * 拼起来会瞬时占用几十 MB 堆内存，几个人同时导出就能把服务拖到 GC 抖动。
 * 这里固定按 {@link #FETCH_SIZE} 一页一页查、一行一行写，内存占用和总行数无关。
 */
@Service
@Slf4j
public class ProductExportService {

    /**
     * 导出行数上限
     *
     * 超过就不导了，而不是「先导出来再说」：同步导出 5 万行已经要几秒，
     * 20 万行会把 HTTP 连接和数据库都拖住，这种量级应该走异步任务。
     * 直接报错并提示先筛选，比让客户等 3 分钟拿到一个超时好。
     */
    private static final int MAX_EXPORT_ROWS = 50_000;

    /**
     * 每页查询条数
     *
     * 比 PageParam 的 @Max(200) 大：那个限制是给 HTTP 入参用的，
     * 这里是服务端内部自己设的值，不走参数校验。500 条一页 = 5 万行 100 次往返，
     * 再小就变成几百次 count + select，白等。
     */
    private static final int FETCH_SIZE = 500;

    /**
     * 文件级错误码
     *
     * 与 ProductImportService 一样先在本类占一段，正式收敛时挪进 ErrorCodeConstants
     * （1_100_002_200 ~ 1_100_002_299 归导出独占；导入已占用 1_100_002_100）。
     */
    private static final Integer ERR_EXPORT_TOO_MANY = 1_100_002_200;

    /**
     * 表头，14 列
     *
     * 前 13 列与 ProductImportService.writeTemplate() 的模板逐字一致（顺序也一致），
     * 最后一列「可见范围」是导出多出来的。
     *
     * 可见范围列导入侧已支持（0.3.135）：ProductImportService.COLUMN_ALIASES 加了「可见范围」别名，
     * ProductImportRow 加了 scope 字段，toInsertDO 按行裁决（行值优先，无则用批次口径）。
     * 导出 → 导入 round-trip 不再丢 scope。普通租户即使 Excel 写「公开」也仍被 resolveScope 强制私有。
     */
    private static final String[] HEADERS = {
            "产品名称", "型号", "条码", "类别", "品牌", "单位", "市场价", "成本价",
            "最低零售价", "安装费", "调试费", "图片", "描述", "可见范围"
    };

    private static final String FILE_PREFIX = "产品库_";
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Resource
    private ProductService productService;
    @Resource
    private CategoryMapper categoryMapper;
    @Resource
    private SaasBrandMapper brandMapper;

    /**
     * 按列表页同样的筛选条件导出 CSV
     *
     * @param reqVO 复用列表的分页请求（name/model/barcode/categoryId/brandId/status/scope），
     *              其中的 pageNo/pageSize 会被本方法覆盖，调用方传什么都无所谓
     */
    public void export(ProductPageReqVO reqVO, boolean withCost, HttpServletResponse response) throws IOException {
        long start = System.currentTimeMillis();

        // 1. 先数，再决定导不导。
        //    必须「先 count」：查出来再判断意味着已经把这 20 万行读进内存了，那正是要避免的事。
        //    这里借列表接口的 pageSize=1 拿 total，省得为了一个 count 把筛选条件在导出侧再写一遍
        //    —— 条件写两遍就一定会有一天两边不一致。
        long total = count(reqVO);
        if (total > MAX_EXPORT_ROWS) {
            throw new ServiceException(ERR_EXPORT_TOO_MANY,
                    "导出条数过多（当前 " + total + " 条），请先筛选后再导出");
        }

        // 2. 类别/品牌 id → 名称。必须先查完再开写：
        //    一旦往 response 里写了字节，后面再抛异常就来不及返回 JSON 错误了。
        Map<Long, String> categoryNames = loadCategoryNames();
        Map<Long, String> brandNames = loadBrandNames();

        // 3. 响应头。BOM 必须自己写：setCharacterEncoding 只影响字节编码，不会加 BOM。
        response.setCharacterEncoding("UTF-8");
        response.setContentType("text/csv;charset=UTF-8");
        response.addHeader("Content-Disposition",
                "attachment;filename=" + HttpUtils.encodeUtf8(buildFilename()));
        PrintWriter writer = response.getWriter();
        writer.write('\uFEFF');
        writeRow(writer, HEADERS);

        // 4. 一页一页查、一行一行写
        ProductPageReqVO query = BeanUtil.copyProperties(reqVO, ProductPageReqVO.class);
        query.setPageSize(FETCH_SIZE);
        long written = 0;
        int pageNo = 1;
        while (written < total) {
            query.setPageNo(pageNo);
            PageResult<ProductDO> page = productService.getProductPage(query);
            List<ProductDO> list = page.getList();
            if (list == null || list.isEmpty()) {
                break;
            }
            for (ProductDO product : list) {
                writeRow(writer, toRow(product, categoryNames, brandNames, withCost));
            }
            written += list.size();
            // 不足一页说明已经是最后一页，不用再空跑一次 count
            if (list.size() < FETCH_SIZE) {
                break;
            }
            pageNo++;
        }
        writer.flush();

        long cost = System.currentTimeMillis() - start;
        log.info("[export][导出 {} 条产品，耗时 {}ms，筛选条件：name={} categoryId={} scope={}]",
                written, cost, reqVO.getName(), reqVO.getCategoryId(), reqVO.getScope());
    }

    // ==================== 查询 ====================

    /** 只取总数：pageSize=1 让分页插件只跑 count + 一行数据，不把全表拉进内存 */
    private long count(ProductPageReqVO reqVO) {
        ProductPageReqVO probe = BeanUtil.copyProperties(reqVO, ProductPageReqVO.class);
        probe.setPageNo(1);
        probe.setPageSize(1);
        PageResult<ProductDO> page = productService.getProductPage(probe);
        return page.getTotal() == null ? 0L : page.getTotal();
    }

    /**
     * 类别 id → 名称
     *
     * 这里必须 executeIgnore：公开产品（scope=2）属于平台租户，它的 categoryId 指向平台的类别，
     * 带着当前租户的拦截器查会查不到，导出的「类别」列就是空的 ——
     * 空类别导回去，客户的产品会默默丢掉分类。
     * 只按 id 取名称，不会把别的租户的数据暴露给前端（能出现在导出里的 id 都是这个租户可见的产品自带的）。
     */
    private Map<Long, String> loadCategoryNames() {
        return TenantUtils.executeIgnore(() -> {
            List<CategoryDO> list = categoryMapper.selectList();
            Map<Long, String> map = new HashMap<>(list.size() * 2);
            for (CategoryDO category : list) {
                if (category.getId() != null && category.getName() != null) {
                    map.putIfAbsent(category.getId(), category.getName());
                }
            }
            return map;
        });
    }

    private Map<Long, String> loadBrandNames() {
        return TenantUtils.executeIgnore(() -> {
            List<BrandDO> list = brandMapper.selectList();
            Map<Long, String> map = new HashMap<>(list.size() * 2);
            for (BrandDO brand : list) {
                if (brand.getId() != null && brand.getName() != null) {
                    map.putIfAbsent(brand.getId(), brand.getName());
                }
            }
            return map;
        });
    }

    // ==================== 行 → 单元格 ====================

    private String[] toRow(ProductDO product,
                           Map<Long, String> categoryNames, Map<Long, String> brandNames,
                           boolean withCost) {
        String[] cells = new String[HEADERS.length];
        cells[0] = product.getName();
        cells[1] = product.getModel();
        cells[2] = product.getBarcode();
        cells[3] = product.getCategoryId() == null ? null : categoryNames.get(product.getCategoryId());
        cells[4] = product.getBrandId() == null ? null : brandNames.get(product.getBrandId());
        cells[5] = product.getUnit();
        cells[6] = money(product.getMarketPrice());
        // 成本价只给有 saas:product:cost 权限的人。列位置保留（空值），
        // 这样「导出再导入」的表头对得上，没权限的人只是这一列是空的，
        // 而空值在导入侧按「不填」处理，不会把别人的成本覆盖成 0
        cells[7] = withCost ? money(product.getCostPrice()) : null;
        cells[8] = money(product.getMinRetailPrice());
        cells[9] = money(product.getInstallFee());
        cells[10] = money(product.getDebugFee());
        cells[11] = product.getImageUrl();
        cells[12] = product.getIntro();
        cells[13] = scopeText(product.getScope());
        return cells;
    }

    /**
     * 金额：固定两位小数的纯数字
     *
     * toPlainString 而不是 toString：toString 在值很小时会输出 1E+2 这种科学计数法，
     * 导入侧的 BigDecimal 虽然也能解析，但客户在 Excel 里看到的是一串看不懂的东西。
     */
    private static String money(BigDecimal value) {
        if (value == null) {
            return null;   // 空 = 这一格没值，导入侧按「不填」处理
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** 可见范围写中文：导入侧要反解回 1/2，写数字客户也看不懂 */
    private static String scopeText(Integer scope) {
        return Integer.valueOf(ProductMapper.SCOPE_PUBLIC).equals(scope) ? "公开" : "私有";
    }

    // ==================== CSV 写出 ====================

    /** 写一行（单元格在这里统一转义），换行用 \n，和导入模板保持一致 */
    private void writeRow(PrintWriter writer, String[] cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(csv(cells[i]));
        }
        writer.write('\n');
    }

    /**
     * CSV 转义（RFC 4180，不引依赖自己实现）
     *
     * 规则：字段里有 逗号 / 双引号 / 换行 / 回车 时整体包双引号，内部的双引号加倍。
     * 另外「首字符是空格或制表符」也包引号 —— 不包的话部分解析器（含 Excel 的某些版本）
     * 会把前导空格当分隔符吃掉，产品名「 XX」和「XX」就分不出来了。
     *
     * 说明：这里刻意不做 trim。产品名里的空格是客户数据的一部分，
     * 导出侧擅自 trim 会让「导出再导入」对不上（导入侧本来就会 trim，但那是它的选择）。
     */
    private static String csv(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        boolean needQuote = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ',' || c == '"' || c == '\n' || c == '\r') {
                needQuote = true;
                break;
            }
        }
        if (!needQuote) {
            char head = value.charAt(0);
            needQuote = head == ' ' || head == '\t';
        }
        if (!needQuote) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    private static String buildFilename() {
        return FILE_PREFIX + LocalDate.now().format(FILE_DATE) + ".csv";
    }
}
