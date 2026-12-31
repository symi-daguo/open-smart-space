/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 产品 Response VO")
@Data
public class ProductRespVO {

    private Long id;
    private String name;
    private String model;
    private String barcode;
    private Long categoryId;
    /** 类别名（联表填充，前端直接显示） */
    private String categoryName;
    private Long brandId;
    private String brandName;
    private String unit;

    @Schema(description = "所属产品系列编号")
    private Long seriesId;
    @Schema(description = "所属产品系列名称（联表回填）")
    private String seriesName;
    @Schema(description = "名称全拼（小写）")
    private String pinyin;
    @Schema(description = "名称拼音首字母（小写）")
    private String pinyinAbbr;
    @Schema(description = "结构化规格行（详情或列表批量回填）")
    private java.util.List<ProductSpecRespVO> specs;
    @Schema(description = "规格行数量")
    private Integer specCount;
    @Schema(description = "套餐子项（仅套餐产品有值）")
    private java.util.List<ProductBundleItemRespVO> bundleItems;
    @Schema(description = "套餐子项数量")
    private Integer bundleItemCount;
    @Schema(description = "套餐子项合计价 = Σ(子项市场价 × 数量 × 折扣率 / 100)")
    private BigDecimal bundlePrice;

    private BigDecimal marketPrice;

    /**
     * 成本价（敏感）
     *
     * 只有拿到 saas:product:cost 权限的人才看得到。没有权限时 Controller 会把它置 null，
     * 靠 @JsonInclude(NON_NULL) 让它**整个字段不出现在 JSON 里** ——
     * 留着 null 等于告诉前端「这里有个成本价字段」，前端遮罩（****）只是障眼法，
     * 打开浏览器的 Network 面板照样能读到数。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal costPrice;

    private BigDecimal minRetailPrice;
    /** 等级基准价：定价体系的内部参数，同样是成本性质，无权限时不下发 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private BigDecimal levelBasePrice;

    private BigDecimal installFee;
    private BigDecimal debugFee;

    private Boolean enableSn;
    private Boolean enableBatch;
    private Boolean showOnMap;
    private Boolean allowDiscount;
    private Boolean countSurcharge;

    private String imageUrl;
    private String cadIcon;

    @Schema(description = "点位图标编号（prd_point_icon.id）", example = "1024")
    private Long pointIconId;

    @Schema(description = "点位图标标识，如 light-ceiling；设计器按它匹配图标", example = "light-ceiling")
    private String pointIconKey;

    @Schema(description = "点位图标预览地址（imageUrl 优先，没有则用 svg 源码由前端渲染）")
    private String pointIconUrl;

    @Schema(description = "点位图标类型：1 灯 2 开关 3 插座 4 传感器 5 窗帘 6 空调 7 面板 8 其他", example = "1")
    private Integer pointIconType;
    private String intro;
    private String baseParam;
    private String wiringPlan;

    private Integer status;
    private Boolean isCommon;
    private Boolean isPackage;
    private Boolean multiAttr;
    private LocalDateTime createTime;

    @Schema(description = "可见范围：1 私有 2 公开", example = "1")
    private Integer scope;

    @Schema(description = "可见范围名称，便于前端直接展示", example = "公开")
    private String scopeName;

    @Schema(description = "是否是别的租户的公开产品（前端据此禁用编辑/删除按钮）", example = "false")
    private Boolean readonly;

    @Schema(description = "灯具光通量（流明 lm），设计器照度模拟默认带入；空表示未配置", example = "800")
    private Integer lightFluxLm;

    @Schema(description = "灯具额定功率（W，两位小数）；空表示未配置", example = "12.00")
    private BigDecimal powerW;

    @Schema(description = "光束角（度），0-180；空表示未配置", example = "120")
    private Integer beamAngleDeg;

    @Schema(description = "色温（K）；空表示未配置", example = "4000")
    private Integer colorTempK;
}
