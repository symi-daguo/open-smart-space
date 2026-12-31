/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 产品导入的「一行」——表格里的一行解析 + 校验后的结果
 *
 * 为什么单独一个类而不直接塞 ProductDO：
 *   1. 表格里的类别/品牌是名称，落库前要先换成 id，ProductDO 装不下这个过程态；
 *   2. 一行可能同时有多个字段错误（名称空 + 价格是"面议"），
 *      需要把错误攒在行上一起返回，而不是遇到第一个就抛异常中断整个文件；
 *   3. 行号要保留 excel 里的真实行号（含表头），用户拿着行号能直接定位。
 */
@Data
public class ProductImportRow {

    /** Excel 里的真实行号（从 1 开始，含表头行），报错时给用户看的 */
    private int rowNo;

    // ==================== 原始文本字段 ====================
    private String name;
    private String model;
    private String barcode;
    private String unit;
    /** 类别名称，落库前换 categoryId */
    private String categoryName;
    /** 品牌名称，落库前换 brandId */
    private String brandName;

    // ==================== 解析后的业务字段 ====================
    private Long categoryId;
    private Long brandId;
    private BigDecimal marketPrice;
    private BigDecimal costPrice;
    private BigDecimal minRetailPrice;
    private BigDecimal levelBasePrice;
    private BigDecimal installFee;
    private BigDecimal debugFee;
    private Boolean enableSn;
    private Boolean enableBatch;
    private Boolean showOnMap;
    private Boolean allowDiscount;
    private Boolean countSurcharge;
    private String imageUrl;
    /**
     * 多图（「图片（多张）」列，用 | 或 ; 分隔）
     *
     * 和 imageUrl 的关系：imageUrl 是主图（落在 prd_product.image_url），
     * 这里是全部图（落在 prd_product_image）。合并后第一个元素与 imageUrl 相同。
     */
    private List<String> imageUrls = new ArrayList<>();
    /**
     * 图片分组名（「产品组」列）
     *
     * 原系统 /configproduct/productimage 是按「产品组」组织的，导出通常带这一列。
     * 有这个值：图片落到同名分组（不存在就自动建顶级组）；空：group_id 留空。
     */
    private String imageGroupName;
    private String cadIcon;
    private String intro;
    private String baseParam;
    private String wiringPlan;
    private Integer status;

    /**
     * 可见范围：1 本租户私有 / 2 公开；null 表示「按本次导入批次的口径」。
     *
     * 导出（ProductExportService，14 列）比导入模板多这一列。之前导入不认它，
     * 导致「导出的公开产品再导回来变私有」。现在读进来，最终仍由
     * resolveScope() 做安全裁决（非平台租户一律强制 1，不能用 Excel 塞公共库）。
     */
    private Integer scope;

    /** 本行的字段级错误，预检与执行都靠它输出「第几行第几列错在哪」 */
    private final List<FieldError> errors = new ArrayList<>();

    /**
     * 不阻断导入的提醒（例如「合并重复行」后图片超过单产品上限）
     *
     * 和 errors 分开：errors 会让这一行不落库，warnings 只是提示用户核对，
     * 混在一起会让「图片多了几张」的产品整个导不进来。
     */
    private final List<FieldError> warnings = new ArrayList<>();

    /** 合并后图片超限的提醒只记一次，避免十几行合并时刷出十几条一样的 */
    private boolean imageWarningAdded;

    public void addError(String field, String value, String reason) {
        errors.add(new FieldError(field, value, reason));
    }

    public void addWarning(String field, String value, String reason) {
        warnings.add(new FieldError(field, value, reason));
    }

    public boolean hasError() {
        return !errors.isEmpty();
    }

    /** 本行用来做幂等判定的键；barcode > model > name，三级互斥 */
    public ImportKey key() {
        if (notBlank(barcode)) {
            return new ImportKey(KeyType.BARCODE, normalize(barcode));
        }
        if (notBlank(model)) {
            return new ImportKey(KeyType.MODEL, normalize(model));
        }
        return new ImportKey(KeyType.NAME, normalize(name));
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    /**
     * 键归一化：去首尾空白 + 转小写
     *
     * 只做这两件事，不做「去标点」「去型号后缀」这类聪明事——
     * 一旦归一化过头，两个本来不同的产品会被判成同一个，导入后互相覆盖，比重复更糟。
     */
    static String normalize(String s) {
        return s == null ? null : s.trim().toLowerCase(java.util.Locale.ROOT);
    }

    /** 幂等键类型：三级优先级互斥，命中哪级就只在那级里查 */
    public enum KeyType { BARCODE, MODEL, NAME }

    @Data
    @AllArgsConstructor
    public static class ImportKey {
        private KeyType type;
        private String value;
    }

    /** 字段级错误。value 保留原始文本，用户才知道是哪个值写错了 */
    @Data
    @AllArgsConstructor
    public static class FieldError {
        private String field;
        private String value;
        private String reason;
    }
}
