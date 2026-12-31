/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.stock;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 销售单明细 DO
 *
 * 一行 = 一个「产品 + 批次」。同一张单里同一个产品分两批出，就是两行 ——
 * 合成一行会让出库时的批次无从选择（批次决定成本，成本决定毛利）。
 *
 * gift 是独立字段而不是「price = 0」：
 *   「卖 0 元」和「送」在业务上是两件事，前者可能是录入错误，后者要单独统计赠品率。
 *   但两者的库存处理相同 —— 都真真切切扣数量。
 */
@TableName("stock_sale_order_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockSaleOrderItemDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long orderId;
    private Long productId;
    private String batchNo;

    private Integer quantity;
    /** 成交单价；赠品行记 0 */
    private BigDecimal price;
    /** 金额 = 数量 * 单价；赠品行记 0 */
    private BigDecimal amount;
    /** 是否赠品：金额 0 但仍扣库存 */
    private Boolean gift;

    private String remark;

}
