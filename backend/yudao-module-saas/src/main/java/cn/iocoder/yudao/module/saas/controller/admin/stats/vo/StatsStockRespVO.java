/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 库存统计 Response VO
 *
 * 库存总值一律用 stock_balance.cost_price（该行的加权平均成本），
 * **不**去 join prd_product.cost_price：
 *   ① 加权成本才是「钱压在这批货上」的真实金额，产品当前成本价是「再买一批要多少钱」；
 *   ② 原生 SQL 的 LEFT JOIN 会被租户拦截器补上 p.tenant_id 条件，
 *      公开产品（scope = 2，属平台租户）在这一步就取不到价，反而被算成 0，
 *      库存总值会凭空少一截。
 *   ｜「库存资金占用」页（StockServiceImpl.getCapitalOccupation）用的也是 cost_price，口径一致。
 */
@Schema(description = "管理后台 - 库存统计 Response VO")
@Data
public class StatsStockRespVO {

    @Schema(description = "SKU 数（在库的不同产品个数）", example = "128")
    private Long skuCount = 0L;

    @Schema(description = "库存总数量", example = "3620")
    private Long totalQuantity = 0L;

    @Schema(description = "库存总价值", example = "286000.00")
    private BigDecimal totalValue = BigDecimal.ZERO;

    @Schema(description = "按仓库分组")
    private List<StatsCommonVO.WarehouseStat> byWarehouse;

    @Schema(description = "滞销预警：超过 60 天没有出库流水的产品")
    private List<StatsCommonVO.SlowMoving> slowMoving;

    @Schema(description = "滞销判定天数", example = "60")
    private Integer slowMovingDays = 60;

    @Schema(description = "本月出库总量", example = "1860")
    private Long monthOutQuantity = 0L;

    @Schema(description = "平均库存量 =（期初 + 期末）/ 2", example = "3720")
    private BigDecimal avgQuantity = BigDecimal.ZERO;

    @Schema(description = "库存周转次数 = 出库总量 / 平均库存量，保留 2 位", example = "0.50")
    private BigDecimal turnoverRate = BigDecimal.ZERO;

    @Schema(description = "周转口径说明，直接展示给用户")
    private String turnoverNote;

}
