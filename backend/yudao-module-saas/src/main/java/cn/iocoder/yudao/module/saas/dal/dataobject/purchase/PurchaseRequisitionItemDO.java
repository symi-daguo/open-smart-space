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
 * 要货单明细 DO
 *
 * 与 pur_order_item 的做法不同，这里继承 TenantBaseDO（带 tenant_id 列与 deleted）：
 * 一张要货单的明细会被反复改（现场加料/减料），保留逻辑删除便于追溯改动历史，
 * 而采购单明细是「整单替换」语义，没有追溯需求。
 *
 * amount = quantity * expectPrice，由后端算；前端传的值不采信。
 */
@TableName("pur_requisition_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseRequisitionItemDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long reqId;
    private Long productId;

    private Integer quantity;
    /** 期望单价，转采购单时作为采购单价初值 */
    private BigDecimal expectPrice;
    /** 金额 = quantity * expectPrice，后端计算 */
    private BigDecimal amount;

    private String remark;

}
