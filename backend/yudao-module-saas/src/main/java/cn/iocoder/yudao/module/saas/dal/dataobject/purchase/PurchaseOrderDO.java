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
import java.time.LocalDate;

/**
 * 采购单 DO
 *
 * 只存表头。明细在 pur_order_item，两者没有用 MP 的嵌套映射，
 * 而是 Service 里显式「先删后插」——明细是表头的子集，不需要保留自己的 id。
 *
 * total_amount 一定由后端按明细重算，不信任前端传上来的值。
 */
@TableName("pur_order")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseOrderDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 归属门店/部门 */
    private Long deptId;
    /** 单号 CG + yyyyMMdd + 4 位序号，系统生成，不允许前端改 */
    private String orderNo;
    private Long supplierId;
    /** 预计入哪个仓（仓库模块未落地前可为空） */
    private Long warehouseId;

    /** 1 草稿 2 待审核 3 已审核 4 已入库 5 已取消 */
    private Integer status;

    /** 采购总额 = sum(明细 amount)，后端计算 */
    private BigDecimal totalAmount;
    /** 已收数量 = sum(明细 received_qty)，收货动作（采购入库/手工入库回写）由后端汇总，前端不可改 */
    private Integer receivedQty;
    /** 预计到货日期 */
    private LocalDate expectDate;
    private String remark;
}
