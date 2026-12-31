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
 * 库存盘点明细 DO
 *
 * 一个「产品 + 批次」一行，创建盘点单时按 stock_balance 快照生成。
 * book_qty 只在建单那一刻有意义：之后账面无论怎么变，它都不会更新（历史快照，供审计）。
 *
 * 因此 <b>审核落账不能用 diff_qty</b>：diff_qty 是录入实盘数时按 book_qty 算的，
 * 盘点期间只要有出入库，它就已经过期（实盘 7、快照账面 10 → -3，
 * 但审核时账面可能已是 7，再落 -3 就把出库扣了两次）。
 * 审核时按「实盘 - 审核那一刻的余额」重算差异，见 StockTakeServiceImpl.approveTake。
 *
 * actualQty 允许为 NULL：NULL = 还没盘；0 = 盘了但一件不剩（要落盘亏）。
 * 这两个含义完全不同，所以不能用 0 当默认值。
 */
@TableName("stock_take_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockTakeItemDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long takeId;

    /** 冗余仓库：审核落账时直接用它调 changeStock，不必回查主表 */
    private Long warehouseId;

    private Long productId;
    private String batchNo;

    /**
     * 账面数量（创建时的余额快照，审核时保持不变）
     *
     * 只用于展示「这单是对着什么账发起盘点的」和算现场差异金额，
     * 审核落账的账面基准是审核那一刻的余额，见类注释。
     */
    private Integer bookQty;
    /** 实盘数量，NULL 表示尚未录入 */
    private Integer actualQty;
    /**
     * 录入实盘数时算出的差异 = 实盘 - 建单快照账面；正数盘盈、负数盘亏
     *
     * 仅作现场留痕与差异金额依据，<b>审核落账不读这个字段</b>（期间可能已有出入库，见类注释）。
     */
    private Integer diffQty;
    /** 快照成本价，用于算差异金额 */
    private BigDecimal costPrice;
    /** 差异金额 = 差异数量 * 快照成本价 */
    private BigDecimal diffAmount;

    private String remark;

}
