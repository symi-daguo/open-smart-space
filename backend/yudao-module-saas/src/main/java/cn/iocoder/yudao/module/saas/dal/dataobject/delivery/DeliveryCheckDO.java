/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.delivery;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@TableName("prj_delivery_check")
@Data
@EqualsAndHashCode(callSuper = true)
public class DeliveryCheckDO extends TenantBaseDO {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long projectId;
    private String projectName;
    /** 1 水电交底 2 调试 3 验收 4 交付资料 */
    private Integer phase;
    private String title;
    private String checklistJson;
    /** 0 待完成 1 已完成 */
    private Integer status;
    private Long ownerUserId;
    private LocalDateTime dueDate;
    private LocalDateTime completedTime;
    private String fileUrls;
    private String result;
    private Long deptId;
    private String remark;
}
