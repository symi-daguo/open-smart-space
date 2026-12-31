/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 要货单新增 / 修改 Request VO
 *
 * 一次提交「表头 + 明细」。明细里不传 amount：金额一律后端 quantity * expectPrice 重算。
 * supplierId 可空（现场可能还不知道找谁买），但转采购单时必填 —— 那时才有供应商维度。
 */
@Schema(description = "管理后台 - 要货单新增/修改 Request VO")
@Data
public class PurchaseRequisitionSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "归属门店/部门")
    private Long deptId;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择项目")
    private Long projectId;

    @Schema(description = "供应商编号，可空；转采购单时必须填")
    private Long supplierId;

    @Schema(description = "需求日期", example = "yyyy-MM-dd")
    private LocalDate requireDate;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "要货明细，至少一行")
    @Valid
    @NotEmpty(message = "要货单至少要有一行明细")
    private List<Item> items;

    /** 要货明细行 */
    @Data
    public static class Item {
        @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "明细必须选产品")
        private Long productId;

        @Schema(description = "数量", example = "10")
        private Integer quantity;

        @Schema(description = "期望单价", example = "128.00")
        private BigDecimal expectPrice;

        @Schema(description = "备注")
        private String remark;
    }

}
