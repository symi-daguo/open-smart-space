/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 方案材料保存 Request VO（整单替换）
 *
 * 语义：把「这个方案现在用哪些材料」整体覆盖保存 —— 先清空后插入。
 * 为什么不做逐行增删改：材料清单是一次配完的（选材 → 填数量），
 * 逐行接口会让前端在「删一行再插一行」时产生中间态，金额小计短暂对不上。
 *
 * unitPrice 传空时后端按材料库的售价兜底；amount 一律后端算（quantity × unitPrice）。
 */
@Schema(description = "管理后台 - 方案材料保存 Request VO")
@Data
public class PlanMaterialSaveReqVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "方案不能为空")
    private Long planId;

    @Schema(description = "材料明细")
    @Valid
    private List<Item> items;

    @Schema(description = "方案材料明细行")
    @Data
    public static class Item {

        @Schema(description = "材料编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "材料明细必须选材料")
        private Long materialId;

        @Schema(description = "数量（允许小数，线缆按米）", example = "35.5")
        private BigDecimal quantity;

        @Schema(description = "单价；不传时取材料库的售价")
        private BigDecimal unitPrice;

        @Schema(description = "备注")
        private String remark;
    }
}
