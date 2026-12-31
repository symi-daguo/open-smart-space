/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 产品新增/修改 Request VO")
@Data
public class ProductSaveReqVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "产品名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "零火智能开关（单键）")
    @NotEmpty(message = "产品名称不能为空")
    private String name;

    @Schema(description = "产品型号", example = "QBKG12LM")
    private String model;

    @Schema(description = "条码", example = "DEMO-001")
    private String barcode;

    @Schema(description = "所属产品系列编号")
    private Long seriesId;

    @Schema(description = "结构化规格行；传入即整体替换，不传表示不改动规格")
    private java.util.List<ProductSpecSaveReqVO> specs;

    @Schema(description = "套餐子项；isPackage=true 时传入整体替换")
    private java.util.List<ProductBundleItemSaveReqVO> bundleItems;

    @Schema(description = "类别编号")
    private Long categoryId;

    @Schema(description = "品牌编号")
    private Long brandId;

    @Schema(description = "单位", example = "个")
    private String unit;

    @Schema(description = "市场价", requiredMode = Schema.RequiredMode.REQUIRED, example = "299.00")
    @NotNull(message = "市场价不能为空")
    private BigDecimal marketPrice;

    @Schema(description = "成本价", requiredMode = Schema.RequiredMode.REQUIRED, example = "158.00")
    @NotNull(message = "成本价不能为空")
    private BigDecimal costPrice;

    @Schema(description = "最低零售价（报价硬下限）", example = "199.00")
    private BigDecimal minRetailPrice;

    @Schema(description = "等级基准价", example = "238.00")
    private BigDecimal levelBasePrice;

    @Schema(description = "安装费", example = "20.00")
    private BigDecimal installFee;

    @Schema(description = "调试费", example = "0.00")
    private BigDecimal debugFee;

    @Schema(description = "序列号管理")
    private Boolean enableSn;

    @Schema(description = "批次号管理")
    private Boolean enableBatch;

    @Schema(description = "点位图显示")
    private Boolean showOnMap;

    @Schema(description = "参与打折")
    private Boolean allowDiscount;

    @Schema(description = "统计附加费")
    private Boolean countSurcharge;

    @Schema(description = "产品图片")
    private String imageUrl;

    @Schema(description = "CAD 图标")
    private String cadIcon;

    @Schema(description = "点位图标编号（prd_point_icon.id）；为空表示未选，设计器按点位类型兜底",
            example = "1024")
    private Long pointIconId;

    @Schema(description = "产品介绍")
    private String intro;

    @Schema(description = "基础参数")
    private String baseParam;

    @Schema(description = "布线方案")
    private String wiringPlan;

    @Schema(description = "状态：0 有效 1 失效", example = "0")
    private Integer status;

    @Schema(description = "常用产品")
    private Boolean isCommon;

    @Schema(description = "套餐")
    private Boolean isPackage;

    @Schema(description = "多属性（SKU）")
    private Boolean multiAttr;

    @Schema(description = "可见范围：1 私有 2 公开（只有平台租户能设为公开）", example = "1")
    private Integer scope;

    @Schema(description = "灯具光通量（流明 lm），设计器照度模拟默认带入；空表示未配置", example = "800")
    private Integer lightFluxLm;

    @Schema(description = "灯具额定功率（W，两位小数）；空表示未配置", example = "12.00")
    private BigDecimal powerW;

    @Schema(description = "光束角（度），0-180；空表示未配置", example = "120")
    private Integer beamAngleDeg;

    @Schema(description = "色温（K）；空表示未配置", example = "4000")
    private Integer colorTempK;
}
