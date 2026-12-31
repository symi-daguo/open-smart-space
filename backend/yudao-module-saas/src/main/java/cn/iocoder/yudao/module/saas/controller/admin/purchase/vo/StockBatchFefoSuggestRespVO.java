/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * FEFO 出库建议 Response VO
 *
 * 只给建议，不动库存 —— 具体扣哪一批允许人工调整：
 * 仓管员站在货架前，看到的东西比系统多（这箱破了、那箱要留给某个项目），
 * 系统一意孤行按有效期扣，人反而要去做反向调整。
 * 人工改完的清单再提交给 /batch/outbound 执行。
 */
@Schema(description = "管理后台 - FEFO 出库建议 Response VO")
@Data
public class StockBatchFefoSuggestRespVO {

    @Schema(description = "产品编号")
    private Long productId;
    @Schema(description = "产品名称")
    private String productName;

    @Schema(description = "仓库编号")
    private Long warehouseId;
    @Schema(description = "仓库名称")
    private String warehouseName;

    @Schema(description = "本次要出库的数量")
    private Integer requestQty;
    @Schema(description = "该仓库该产品的可用总量")
    private Integer totalAvailable;
    @Schema(description = "可用量是否够")
    private Boolean enough;

    @Schema(description = "建议扣减明细，按有效期升序")
    private List<Row> rows;

    @Schema(description = "建议行")
    @Data
    public static class Row {
        private String batchNo;
        private LocalDate expireDate;
        /** 该批次在该仓库的可用量 */
        private Integer availableQty;
        /** 建议从该批次出多少 */
        private Integer suggestQty;
        /** 是否已过期：过期的批次仍会排在前面，但高亮提醒先核对 */
        private Boolean expired;
        private Long daysToExpire;
    }

}
