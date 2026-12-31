/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.project;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 施工任务 DO —— 施工矩阵里的一格
 *
 * 一行 = 一个项目 × 一个阶段 × 一个操作。默认 8 阶段 × 5 操作 = 40 行。
 * 唯一键 uk_prj_task(project_id, stage_name, action) 保证不会重复生成。
 *
 * 注意：这张表只有 create_time，没有 updater / update_time / deleted，
 * 所以**不能**继承 TenantBaseDO（会多出三个表里不存在的字段，insert 直接报列不存在）。
 * tenant_id 由 tenant interceptor 在 SQL 层自动补，字段留在这里只是为了能读出来。
 *
 * participants（BIGINT[]）暂不映射：MyBatis 没有开箱的数组 TypeHandler，
 * 而这一版的需求只到「一个任务一个负责人」，多人参与先用不到。
 */
@TableName("prj_task")
@Data
public class ProjectTaskDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 租户编号，由框架自动填充/过滤 */
    private Long tenantId;

    private Long projectId;

    /** 阶段名，如「管线敷设」 */
    private String stageName;
    /** 阶段顺序 1-8，决定矩阵的行顺序 */
    private Integer stageSort;

    /** 操作名：派工 / 开工 / 完工 / 验收 / 签字 */
    private String action;
    /** 操作顺序 1-5，决定矩阵的列顺序 */
    private Integer actionSort;

    /** 状态：0 待开始 1 进行中 2 已完成 3 已验收 4 已归档 */
    private Integer status;

    /** 负责人（默认落项目经理，可在矩阵里改） */
    private Long ownerId;

    /** 实际开始时间：状态首次 >= 1 时打点 */
    private LocalDateTime startTime;
    /** 实际完成时间：状态首次 >= 2 时打点 */
    private LocalDateTime endTime;

    private String remark;

    private LocalDateTime createTime;
}
