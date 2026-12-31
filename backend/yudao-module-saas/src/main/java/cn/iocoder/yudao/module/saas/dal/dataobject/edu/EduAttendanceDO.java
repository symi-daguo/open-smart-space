/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.edu;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 教育 - 考勤 DO
 *
 * 一行 = 某次课（edu_schedule.id）× 某个学员（edu_student.id）。
 * 唯一索引 uk_edu_attendance(schedule_id, student_id) 保证同一课次同一学员只有一条，
 * 所以「生成名单」可以重复点，不会插出重复行。
 */
@TableName("edu_attendance")
@Data
@EqualsAndHashCode(callSuper = true)
public class EduAttendanceDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 课次 edu_schedule.id */
    private Long scheduleId;

    /** 学员 edu_student.id */
    private Long studentId;

    /** 0 未到 1 到场 2 迟到 3 请假 */
    private Integer status;

    private LocalDateTime checkTime;

    private String remark;
}
