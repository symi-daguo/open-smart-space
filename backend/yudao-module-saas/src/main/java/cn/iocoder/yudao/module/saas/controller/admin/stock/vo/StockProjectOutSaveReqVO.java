/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 项目出货单保存 Request VO（新建与修改共用）
 *
 * 明细行**没有**价格字段：项目出货的金额是成本，成本由出库瞬间的余额加权成本决定，
 * 前端传成本等于让人给项目成本定价。这里只允许传数量与施工阶段。
 */
@Schema(description = "管理后台 - 项目出货单保存 Request VO")
@Data
public class StockProjectOutSaveReqVO {

    @Schema(description = "出货单编号，空表示新建")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择项目")
    private Long projectId;

    @Schema(description = "出库仓库编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择仓库")
    private Long warehouseId;

    @Schema(description = "领用人姓名", example = "张师傅")
    private String receiverName;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "明细行", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请至少添加一行明细")
    @Valid
    private List<Item> items;

    @Schema(description = "项目出货明细行")
    @Data
    public static class Item {

        @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "请选择产品")
        private Long productId;

        @Schema(description = "批次号，可空表示不分批次")
        private String batchNo;

        @Schema(description = "数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "4")
        @NotNull(message = "数量不能为空")
        @Min(value = 1, message = "数量必须大于 0")
        private Integer quantity;

        @Schema(description = "施工阶段，如「管线敷设」「设备安装」")
        private String stageName;

        /** SN 码在出货动作里录入（{@link StockSnShipReqVO}），不在草稿上填 —— 理由见销售单的同名字段 */
        @Schema(description = "行备注")
        private String remark;

    }

}
