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

import java.time.LocalDateTime;

/**
 * 备货单 DO
 *
 * 状态机：1 草稿 → 2 备货中 → 3 已入库；1/2 → 4 已作废。
 * 「已入库」是终态且不可回退：那一刻货已经通过 StockService 写进了库存与流水，
 * 作废一张已入库的备货单只会留下「查不到单据的库存增加」。
 *
 * warehouse_id NOT NULL：库存余额按仓库分行，没有仓库就没有行，
 * 强行入库只能落一个假仓库，后面永远对不上账。
 */
@TableName("pur_stock_prep")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseStockPrepDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long deptId;

    /** 备货单号：BH + yyyyMMdd + 4 位当日序号 */
    private String prepNo;

    private Long warehouseId;

    /** 1 草稿 2 备货中 3 已入库 4 已作废 */
    private Integer status;

    private Long applicantId;

    /** 入库完成时间 */
    private LocalDateTime instockTime;

    private String remark;

}
