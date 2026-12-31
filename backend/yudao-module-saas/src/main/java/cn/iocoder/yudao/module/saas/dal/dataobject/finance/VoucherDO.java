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
 * 收支凭证 DO
 *
 * 这是财务板块的「原始记录」：谁、哪天、收了/付了多少钱、为什么。
 * 用户可以修改它、删除它，但一旦改动，底层 {@link FinanceFlowDO 资金流水}
 * 会以「冲正 + 重新记账」的方式留下痕迹，历史不会被抹掉。
 *
 * 金额用 BigDecimal，数据库 numeric(14,2)。绝不用 double —— 0.1 + 0.2 != 0.3
 * 在账上就是「少了 1 分钱」，对账时找不到原因。
 */
@TableName("fin_voucher")
@Data
@EqualsAndHashCode(callSuper = true)
public class VoucherDO extends TenantBaseDO {

    /** 编号，雪花算法生成 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 部门编号（三级组织：总部 / 区域 / 门店） */
    private Long deptId;

    /** 凭证单号，系统生成：SZ/ZZ + yyyyMMdd + 4 位当日序号 */
    private String voucherNo;

    /** 收支类型：1 收入 2 支出 */
    private Integer bizType;

    /** 金额，必须 > 0，最多两位小数 */
    private BigDecimal amount;

    /** 收入类别：回款 / 预收 / 其他（bizType = 1 时必填） */
    private String incomeType;

    /** 支出类别：采购 / 人工 / 材料 / 差旅 / 其他（bizType = 2 时必填） */
    private String expenseType;

    /** 关联项目编号（可空，不跨模块校验） */
    private Long projectId;

    /** 关联合同编号（可空）；收入凭证按合同归集，支持「这份合同收了多少、还差多少」 */
    private Long contractId;

    /** 关联客户编号（可空，不跨模块校验） */
    private Long customerId;

    /** 收付款方式：1 现金 2 银行 3 微信 4 支付宝 5 承兑 */
    private Integer payMethod;

    /** 收付款时间（业务时间，账期按它归集，不是 create_time） */
    private LocalDateTime payTime;

    /** 收付款账户，如「工行 6222****1234」 */
    private String account;

    private String remark;

    /** 状态：0 已记账 1 已冲正 */
    private Integer status;
}
