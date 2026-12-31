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
 * 采购单新增 / 修改 Request VO
 *
 * 一次提交「表头 + 明细」。明细里不传 amount：金额一律由后端 quantity * price 重算，
 * 前端算出来的值只用于展示，进库前必须以后端结果为准。
 */
@Schema(description = "管理后台 - 采购单新增/修改 Request VO")
@Data
public class PurchaseOrderSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "归属门店/部门", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "必须选择归属门店")
    private Long deptId;

    @Schema(description = "供应商编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "必须选择供应商")
    private Long supplierId;

    @Schema(description = "入库仓库；留空则「标记入库」时落默认仓", example = "1")
    private Long warehouseId;

    @Schema(description = "预计到货日期", example = "yyyy-MM-dd")
    private LocalDate expectDate;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "采购明细，至少一行")
    @Valid
    @NotEmpty(message = "采购单至少要有一行明细")
    private List<Item> items;

    /** 采购明细行 */
    @Data
    public static class Item {
        @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "明细必须选产品")
        private Long productId;

        @Schema(description = "采购数量", example = "10")
        private Integer quantity;

        @Schema(description = "批次号；产品启用批次管理时必填", example = "20261202A")
        private String batchNo;

        @Schema(description = "采购单价", example = "128.00")
        private BigDecimal price;

        @Schema(description = "备注")
        private String remark;
    }
}
