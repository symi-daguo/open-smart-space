/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 盘点单创建 Request VO
 *
 * 两种盘点范围：
 *   - 全盘：productIds 留空 → 按仓库当前所有「账面数量 != 0」的余额行生成明细；
 *   - 抽盘：productIds 非空 → 只盘这些产品（账面为 0 的产品也会生成明细，
 *     否则「账上没有、货架上却有」的盘盈根本录不进来）。
 *
 * 注意：全盘不会为「从未有过库存」的产品生成明细行。要让这类产品参与盘点
 * （典型的盘盈场景），必须用抽盘把它们明确列出来。
 */
@Schema(description = "管理后台 - 库存盘点创建 Request VO")
@Data
public class StockTakeSaveReqVO {

    @Schema(description = "盘点仓库编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择盘点仓库")
    private Long warehouseId;

    @Schema(description = "盘点产品范围，留空表示全盘")
    private List<Long> productIds;

    @Schema(description = "备注")
    private String remark;

}
