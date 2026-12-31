/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.purchase;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 采购明细 DO
 *
 * 刻意不继承 BaseDO：明细是表头的组成部分，没有独立生命周期。
 *  - 不需要 updater / update_time：改单就是整单替换，任何一行被改动都会重新 insert
 *  - 不需要 deleted：删单时物理删除明细，留着逻辑删除的孤儿行只会让统计出错
 * 只保留 create_time 做审计追溯（由 DDL 的 DEFAULT CURRENT_TIMESTAMP 填）。
 */
@TableName("pur_order_item")
@Data
public class PurchaseOrderItemDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;
    private Long orderId;
    private Long productId;

    /** 采购数量 */
    private Integer quantity;
    /** 批次号：产品启用批次管理时必填，入库时按它登记批次台账 */
    private String batchNo;
    /** 采购单价 */
    private BigDecimal price;
    /** 金额 = quantity * price，后端算 */
    private BigDecimal amount;
    /** 已收货数量（入库动作由库存模块回写，采购模块只读） */
    private Integer receivedQty;

    private String remark;
    private LocalDateTime createTime;
}
