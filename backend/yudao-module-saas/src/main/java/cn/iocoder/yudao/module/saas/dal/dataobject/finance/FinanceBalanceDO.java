/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.finance;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 结存归档 DO
 *
 * 按「部门 + 账期(YYYY-MM)」汇总当月的收入 / 支出 / 结存，归档后作为
 * 期末快照留档。
 *
 * 唯一索引 uk_fin_balance_dept_period 保证一个部门一个账期只有一行，
 * 重新归档是**覆盖这一行**而不是再插一行 —— 所以快照永远可以修正，
 * 不会出现「归档页和收支登记页两个数字、谁也不让谁」的死局。
 * status = 0 表示这行被「取消归档」了：留着痕迹，但不再算期末数。
 */
@TableName("fin_balance")
@Data
@EqualsAndHashCode(callSuper = true)
public class FinanceBalanceDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long deptId;

    /** 账期，格式 YYYY-MM，如 yyyy-MM */
    private String period;

    /** 当月收入合计 */
    private BigDecimal incomeTotal;

    /** 当月支出合计 */
    private BigDecimal expenseTotal;

    /** 当月结存 = 收入合计 - 支出合计 */
    private BigDecimal balanceAmount;

    /** 当月有效凭证笔数（不含已冲正） */
    private Integer voucherCount;

    /** 状态：0 未归档（含「归档后又取消归档」） 1 已归档 */
    private Integer status;

    /** 归档时间 */
    private LocalDateTime archivedTime;
}
