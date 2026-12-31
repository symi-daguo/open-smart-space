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

@TableName("sal_commission_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class CommissionItemDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long settlementId;
    private Integer bizType;
    private Long bizId;
    private String bizNo;
    private Long customerId;
    private String customerName;
    private BigDecimal baseAmount;
    private BigDecimal rate;
    private BigDecimal commissionAmount;
    private Long ownerUserId;
    private LocalDateTime bizTime;
    private Long deptId;
    private String remark;
}
