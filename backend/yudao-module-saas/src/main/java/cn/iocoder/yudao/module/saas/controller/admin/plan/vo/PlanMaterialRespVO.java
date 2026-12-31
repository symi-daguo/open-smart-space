/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 方案材料明细 Response VO
 *
 * 材料名称 / 型号 / 单位 / 规格 / 分类是**联表补出来的**，plan_material 表里只存 material_id。
 * 之所以不做快照字段：材料改名后报价单应该跟着改（辅材改名通常是纠错，不是改价），
 * 而单价已经被单元行冻住了，不会因为改材料库而变。
 */
@Schema(description = "管理后台 - 方案材料明细 Response VO")
@Data
public class PlanMaterialRespVO {

    private Long id;
    private Long planId;
    private Long materialId;

    @Schema(description = "材料名称")
    private String materialName;
    @Schema(description = "型号")
    private String materialModel;
    @Schema(description = "单位")
    private String unit;
    @Schema(description = "规格")
    private String spec;
    @Schema(description = "分类")
    private String category;
    @Schema(description = "成本价（仅用于内部核算展示，报价单不出现）")
    private BigDecimal costPrice;

    private BigDecimal quantity;
    private BigDecimal unitPrice;
    @Schema(description = "小计 = quantity × unitPrice")
    private BigDecimal amount;

    private String remark;
    private LocalDateTime createTime;
}
