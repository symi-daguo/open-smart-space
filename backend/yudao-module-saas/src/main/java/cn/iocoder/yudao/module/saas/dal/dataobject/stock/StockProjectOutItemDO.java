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
 * 项目出货明细 DO
 *
 * costPrice 是**出库瞬间**从 stock_balance.cost_price 抄下来的快照，不是每行手填：
 *   1) 手填就等于让人给成本定价，项目成本就成了拍脑袋的数；
 *   2) 出库后再回查余额更不行 —— 下一笔入库会重算加权成本，
 *      同一张三个月前的出货单成本会天天变，项目核算永远结不了账。
 *
 * stageName 让「同一批料发到几个阶段」可以拆开：
 *   一个开关面板可能管线阶段发一半、安装阶段发一半，成本要能分别归集。
 */
@TableName("stock_project_out_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockProjectOutItemDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long outId;
    private Long productId;
    private String batchNo;

    private Integer quantity;
    /** 成本价快照：出货瞬间的加权成本 */
    private BigDecimal costPrice;
    /** 成本金额 = 数量 * 成本价快照 */
    private BigDecimal amount;

    /** 施工阶段，如「管线敷设」「设备安装」 */
    private String stageName;

    private String remark;

}
