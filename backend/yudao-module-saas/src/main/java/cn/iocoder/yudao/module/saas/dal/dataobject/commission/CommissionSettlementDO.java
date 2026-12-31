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
import java.time.LocalDateTime;

@TableName("sal_commission_settlement")
@Data
@EqualsAndHashCode(callSuper = true)
public class CommissionSettlementDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String batchNo;
    private Long ruleId;
    private String ruleName;
    private LocalDateTime periodStart;
    private LocalDateTime periodEnd;
    private Integer itemCount;
    private BigDecimal totalBase;
    private BigDecimal totalCommission;
    /** 0 草稿 1 已确认 */
    private Integer status;
    private LocalDateTime confirmedTime;
    private Long confirmedBy;
    private Long deptId;
    private String remark;
}
