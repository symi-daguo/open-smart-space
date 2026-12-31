/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.review;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@TableName("crm_reception_review")
@Data
@EqualsAndHashCode(callSuper = true)
public class ReceptionReviewDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long receptionId;
    /** 0 未成单 1 成单 */
    private Integer outcome;
    private String reason;
    private String competitor;
    private String summary;
    private String improvement;
    private String nextTask;
    private LocalDateTime nextTaskDue;
    /** 0 待执行 1 已完成 */
    private Integer taskStatus;
    private LocalDateTime completedTime;
    private Long ownerUserId;
    private Long deptId;
    private String remark;
}
