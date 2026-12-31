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
 * 项目出货单 DO（把料发到具体施工项目，对应原平台 /stock/projectstock）
 *
 * 状态机：1 草稿 → 2 待出货 → 3 已出货（终态，不回退、不作废）
 *
 * 为什么没有「已作废」：这张单出货后，库存已经真实发出工地。
 * 要退回走的是另一条业务（项目退料），而不是把单据抹掉 ——
 * 抹掉的话工地上那批货就成了一笔没有来源的出库流水。
 */
@TableName("stock_project_out")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockProjectOutDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 出货单号：XM + yyyyMMdd + 4 位当日序号 */
    private String outNo;

    private Long projectId;
    /** 项目名称快照：项目改名不影响历史单据 */
    private String projectName;

    private Long warehouseId;

    /** 领用人姓名（施工现场人员，不要求是系统用户） */
    private String receiverName;

    /** 1 草稿 2 待出货 3 已出货 */
    private Integer status;

    private LocalDateTime outTime;

    private Integer itemCount;
    private Integer totalQty;
    /** 成本合计：各明细行成本价快照 * 数量 */
    private BigDecimal totalCostAmount;

    private Long outOperatorId;

    private String remark;

}
