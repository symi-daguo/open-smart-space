/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 库存变更 Request VO
 *
 * 入库 / 出库 / 调拨 / 领料四个动作共用：
 *   - 入出库：warehouseId + productId + quantity（入库再加 costPrice）
 *   - 调拨：warehouseId（出）+ toWarehouseId（入）+ quantity
 *   - 领料：warehouseId + productId + quantity + projectId
 * 差异很小，拆四个 VO 只会让前端多写三份几乎一样的表单。
 */
@Schema(description = "管理后台 - 库存变更 Request VO")
@Data
public class StockChangeReqVO {

    @Schema(description = "仓库编号（调拨时为出库仓）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择仓库")
    private Long warehouseId;

    @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择产品")
    private Long productId;

    @Schema(description = "批次号，可空表示不分批次")
    private String batchNo;

    @Schema(description = "数量，必须大于 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "数量不能为空")
    @Min(value = 1, message = "数量必须大于 0")
    private Integer quantity;

    @Schema(description = "成本价（入库必填，出库/领料忽略）", example = "158.00")
    private BigDecimal costPrice;

    @Schema(description = "调拨入库仓库编号（仅调拨使用）")
    private Long toWarehouseId;

    @Schema(description = "项目编号（仅领料使用，领料必须指明项目）")
    private Long projectId;

    @Schema(description = "单据号，留空则自动生成", example = "CG202610290001")
    private String bizNo;

    @Schema(description = "来源单据类型：1 采购 2 项目 3 调拨 4 盘点 5 其他，留空表示手工录入", example = "1")
    private Integer sourceType;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "关联采购单编号（仅手工入库可选）：传入后同一事务内回写采购单明细已收数量、表头汇总与状态；不传则行为与普通手工入库完全一致")
    private Long purchaseOrderId;

}
