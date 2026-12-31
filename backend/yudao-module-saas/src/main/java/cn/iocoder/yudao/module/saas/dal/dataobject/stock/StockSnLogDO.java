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

import java.time.LocalDateTime;

/**
 * SN 序列号台账 DO（prd_product.enable_sn 的实现）
 *
 * 一行 = 一个 SN 从「入库」到「出库」的全生命周期。
 * 唯一索引 uk_stock_sn_code(tenant_id, product_id, sn_code) WHERE deleted = 0
 * 保证一个 SN 在一个产品下只有一条台账 —— 这是挡「重复扫码入库」的最终防线。
 *
 * 为什么是「一行改状态」而不是「一个事件一行」：
 *   唯一索引已经限定了一行一个 SN；要做完整事件流就得去掉唯一索引，
 *   那样脏数据（同一个 SN 两条在库记录）就挡不住了。折中方式是这一行同时记
 *   入库与出库两端（in_biz_no / out_biz_no），追溯时按时间顺序还原流转。
 *
 * 状态机：1 在库 → 2 已出库；2 → 3 已退回（退回后再入库回到 1）；任意 → 4 已报废
 */
@TableName("stock_sn_log")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockSnLogDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long productId;
    /** SN 码，产品维度唯一 */
    private String snCode;
    private Long warehouseId;
    private String batchNo;

    /** 1 在库 2 已出库 3 已退回 4 已报废 */
    private Integer status;

    /** 入库单据号与入库时间 */
    private String inBizNo;
    private LocalDateTime inTime;
    /** 出库单据号、出库来源（1 销售 2 项目出货 3 其他）与出库时间 */
    private String outBizNo;
    private Integer outType;
    private LocalDateTime outTime;

    /** 出库去向：卖给谁 / 发到哪个项目 */
    private Long customerId;
    private Long projectId;

    private String remark;

}
