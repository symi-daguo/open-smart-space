/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.stock;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 库存余额 DO（当前库存）
 *
 * 为什么不继承 TenantBaseDO：
 * 这张表只有 update_time，没有 creator / updater / create_time，也没有 status。
 * 继承 BaseDO 会让 MP 生成包含 creator/updater/create_time 的 INSERT 语句，
 * 直接报 "column creator does not exist"。所以字段全部手写。
 *
 * tenantId 依然保留：MyBatis-Plus 的租户插件靠表名 + 实体判断是否拼 tenant_id 条件，
 * 只要实体没有 @TenantIgnore 就会自动隔离，字段用于查询结果映射。
 *
 * 一个「仓库 + 产品 + 批次」一行，batch_no 为空表示不分批次。
 */
@TableName("stock_balance")
@Data
public class StockBalanceDO implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;
    private Long warehouseId;
    private Long productId;
    /** 批次号，可空 */
    private String batchNo;
    /** 现存数量 */
    private Integer quantity;
    /**
     * 锁定量（预留字段）。
     *
     * <p>当前没有任何业务写入，恒为 0；<b>不要</b>用它做「预占库存」——
     * 真正的并发控制靠 {@code adjustBalance} 的原子 UPDATE（WHERE quantity + delta >= locked_qty），
     * 那个检查是防超卖的兜底，不是靠这个字段实现的。
     *
     * <p>二期若要做订单预占，需要同时补：写入方、释放时机（超时/取消）、
     * 以及 available_qty 在选品页的展示，别只写一半。
     */
    private Integer lockedQty;
    /** 加权平均成本价 */
    private BigDecimal costPrice;
    /** 预警数量，quantity < alarmQty 时前端标红 */
    private Integer alarmQty;
    /** 备货数量（计划采购量，用于补货提醒） */
    private Integer prepareQty;
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;

}
