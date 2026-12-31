/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 缺货预警 VO：下单前先看「哪些产品不够」
 *
 * 口径说明（这条最容易被误解）：
 *   现有库存 = 全部仓库的 (quantity - locked_qty) 之和，或指定仓库的同一口径。
 *   缺口 = 需求数量 - 现有库存（负数按 0 处理 —— 缺 0 个不是「富余 -3 个」）。
 *   这里<b>不锁库存</b>：本接口是给「要不要现在下单」提供决策依据，
 *   真正扣减发生在销售单出库，中间被别的单抢走属于正常业务，不该由预览接口负责。
 */
@Schema(description = "管理后台 - 方案缺货预警 VO")
@Data
public class PlanStockCheckRespVO {

    private Long planId;
    private String planNo;

    @Schema(description = "统计口径的仓库，为空表示全部仓库合计")
    private Long warehouseId;

    @Schema(description = "方案点位总数（明细行数）")
    private Integer totalItems;

    @Schema(description = "涉及的产品种类数")
    private Integer productCount;

    @Schema(description = "库存不足的产品数")
    private Integer shortageCount;

    private List<Item> items;

    @Schema(description = "缺货预警明细（按产品聚合，同一产品出现在多个房间只出一行）")
    @Data
    public static class Item {

        private Long productId;
        private String productName;
        private String productModel;
        private String unit;
        /** 点位类型（当前取产品类别名，见报告说明） */
        private String pointType;

        @Schema(description = "需求数量：该产品在方案里所有点位的数量之和")
        private Integer demandQty;

        @Schema(description = "现有库存（可售 = 现存 - 锁定）")
        private Integer stockQty;

        @Schema(description = "缺口 = 需求 - 库存，最小为 0")
        private Integer gapQty;

        @Schema(description = "是否缺货")
        private Boolean shortage;
    }
}
