/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.purchase;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 备货明细 DO
 *
 * batch_no / costPrice 放在行上：
 * 同一张备货单里 A 产品要批次、B 产品不要，成本价也可能不同。
 *
 * costPrice 允许为空而不是默认 0：库存的加权成本公式里，
 * 入库单价传 0 会把在库成本整体摊薄（10 件 @100 再入 10 件 @0 → 成本变 50），
 * 所以「没填」必须是 null，由 Service 取产品当前成本价兜底，不能落成 0。
 */
@TableName("pur_stock_prep_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseStockPrepItemDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long prepId;
    private Long productId;

    /** 计划备货数量 */
    private Integer prepQty;
    /** 已入库数量，入库时按 prep_qty - received_qty 的差额写入 */
    private Integer receivedQty;

    /** 批次号：产品 enable_batch=true 时必填 */
    private String batchNo;
    /** 入库成本价，空表示取产品当前成本价 */
    private BigDecimal costPrice;

    private String remark;

}
