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

import java.util.List;

/**
 * 按批次出库 Request VO
 *
 * 前端把 FEFO 建议改好后提交这张清单。每一行是一个批次的扣减量，
 * 服务端逐行调用 StockService.stockOut（内部仍是 changeStock），
 * 并同步扣减 stock_batch 台账 —— 两边在同一个事务里，失败一起回滚。
 */
@Schema(description = "管理后台 - 按批次出库 Request VO")
@Data
public class StockBatchOutboundReqVO {

    @Schema(description = "仓库编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择仓库")
    private Long warehouseId;

    @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择产品")
    private Long productId;

    @Schema(description = "单据号，留空自动生成")
    private String bizNo;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "扣减明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @Valid
    @NotEmpty(message = "至少要有一行扣减明细")
    private List<Item> items;

    @Schema(description = "扣减行")
    @Data
    public static class Item {
        @Schema(description = "批次号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "批次号不能为空")
        private String batchNo;

        @Schema(description = "扣减数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
        @NotNull(message = "扣减数量不能为空")
        private Integer quantity;
    }

}
