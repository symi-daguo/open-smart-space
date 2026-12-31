/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.project;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 巡检整改项 DO
 *
 * 巡检时某个项不合格 → 自动生成一条整改项，进入「待整改」清单。
 * 这是巡检单唯一有后续生命周期的部分，所以单独成表：
 * 「这个项目还有几条没整改」必须能按 (tenant_id, project_id, status) 走索引捞出来。
 */
@TableName("biz_inspection_issue")
@Data
@EqualsAndHashCode(callSuper = true)
public class InspectionIssueDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long inspectionId;
    /** 冗余项目编号：整改看板按项目聚合，不必回查巡检单 */
    private Long projectId;

    /** 整改要求（取巡检项的项名 + 备注拼出来） */
    private String description;

    /** 整改期限：巡检时就该定下来，否则整改永远排在明天 */
    private LocalDate dueDate;

    /** 1 待整改 2 已整改 3 已复检 */
    private Integer status;

    /** 复检单号：由整改复检（type=3）的巡检单回填 */
    private String recheckNo;
    private LocalDateTime recheckTime;

    private String remark;

}
