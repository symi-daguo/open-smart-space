/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.commission;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@TableName("sal_commission_rule")
@Data
@EqualsAndHashCode(callSuper = true)
public class CommissionRuleDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String name;
    /** 1 已签合同 */
    private Integer bizType;
    /** 百分比，5 表示 5% */
    private BigDecimal rate;
    private BigDecimal minAmount;
    private BigDecimal maxAmount;
    /** 1 启用 0 停用 */
    private Integer status;
    private Long deptId;
    private String remark;
}
