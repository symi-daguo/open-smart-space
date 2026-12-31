/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 库存余额 Response VO")
@Data
public class StockBalanceRespVO {

    private Long id;

    private Long warehouseId;
    /** 仓库名（联表填充） */
    private String warehouseName;

    private Long productId;
    /** 产品名（联表填充） */
    private String productName;
    private String productModel;
    private String productUnit;

    private String batchNo;

    private Integer quantity;
    private Integer lockedQty;
    /** 可用量 = quantity - lockedQty，前端直接展示，不让浏览器算 */
    private Integer availableQty;

    private BigDecimal costPrice;
    /** 占用资金 = quantity * costPrice */
    private BigDecimal amount;

    private Integer alarmQty;
    private Integer prepareQty;

    /** 是否低于预警线 */
    private Boolean warning;

    @Schema(description = "流水汇总数量（入库 - 出库），账实核对的「实」")
    private Integer flowQty;

    @Schema(description = "账实差异 = 流水汇总 - 账面数量，0 表示对得上")
    private Integer diffQty;

    @Schema(description = "是否有账实差异，前端据此标红")
    private Boolean diff;

    private LocalDateTime updateTime;

}
