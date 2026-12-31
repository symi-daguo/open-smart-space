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
import java.time.LocalDateTime;

/**
 * 销售单 DO（卖给终端客户的出库单）
 *
 * 必须先有 DO 才建表：租户拦截器靠实体类判断要不要拼 tenant_id 条件，
 * 用原生 SQL 查一张没有 DO 的新表，会安静地跨租户读到别家的销售单。
 *
 * 状态机（Service 里强校验）：
 *   1 草稿 → 2 待出库 → 3 已出库
 *   1/2 → 4 已作废（已出库不可作废：库存已经动了，作废只会留下查不到源头的变化）
 *
 * 与项目出货单的区别：这张单的对方是「买货的人」，要算钱（单价/优惠/实收）；
 * 项目出货单的对方是「自己的工地」，只算成本。所以两者的明细字段不一样，不合并成一张表。
 */
@TableName("stock_sale_order")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockSaleOrderDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 销售单号：XS + yyyyMMdd + 4 位当日序号，系统生成 */
    private String orderNo;

    private Long customerId;
    /** 客户名称快照：客户改名后历史单据抬头不变 */
    private String customerName;

    private String receiveAddress;

    private Long warehouseId;

    /** 1 草稿 2 待出库 3 已出库 4 已作废 */
    private Integer status;

    /** 销售员 */
    private Long salesmanId;

    private LocalDateTime orderTime;
    /** 实际出库时间（出库动作成功时写入） */
    private LocalDateTime outTime;

    private Integer itemCount;
    private Integer totalQty;
    /** 明细金额合计（赠品行金额为 0） */
    private BigDecimal totalAmount;
    private BigDecimal discountAmount;
    /** 实收 = totalAmount - discountAmount */
    private BigDecimal actualAmount;

    /** 执行出库的人 */
    private Long outOperatorId;
    private String cancelReason;

    private String remark;

}
