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

@TableName("crm_reception")
@Data
@EqualsAndHashCode(callSuper = true)
public class ReceptionDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String receptionNo;
    private Long customerId;
    /** 关联项目编号（可选，接待转项目后回填） */
    private Long projectId;
    private String customerName;
    private String mobile;
    private String source;
    private Integer status;
    private BigDecimal budgetMin;
    private BigDecimal budgetMax;
    private String houseType;
    private BigDecimal areaSqm;
    private String decisionMaker;
    private String demand;
    private Integer priority;
    private Long ownerUserId;
    private Long deptId;
    private String nextAction;
    private String remark;
}