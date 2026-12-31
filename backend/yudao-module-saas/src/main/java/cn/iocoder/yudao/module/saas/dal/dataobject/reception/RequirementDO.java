/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.reception;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("crm_requirement")
@Data
@EqualsAndHashCode(callSuper = true)
public class RequirementDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long receptionId;
    private Long customerId;
    private Long planId;
    private BigDecimal budgetMin;
    private BigDecimal budgetMax;
    private String houseType;
    private String rooms;
    private BigDecimal areaSqm;
    private String stylePref;
    private String smartFocus;
    private String painPoints;
    private String decisionMaker;
    private String decisionRole;
    private String timeline;
    private String mustHave;
    private String excludeItems;
    private Integer confirmStatus;
    private LocalDateTime confirmedTime;
    private Long confirmedBy;
    private String remark;
}