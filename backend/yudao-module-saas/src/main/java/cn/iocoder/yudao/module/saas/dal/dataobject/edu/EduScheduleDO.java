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

import java.time.LocalDate;

/**
 * 教育 - 排课 DO
 *
 * 一次课 = 一个班级 + 一个日期 + 一个时段。讲师可以另指定（默认继承班级的主讲讲师），
 * 因为同一个班常有客座讲师的单次课。
 */
@TableName("edu_schedule")
@Data
@EqualsAndHashCode(callSuper = true)
public class EduScheduleDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 关联班级 edu_class.id */
    private Long classId;

    private LocalDate lessonDate;

    /** HH:mm，用字符串存而不是 time 类型：前端传的就是 "09:00"，避免时区换算 */
    private String startTime;

    private String endTime;

    /** 本次课讲师 edu_teacher.id；空则用班级的主讲讲师 */
    private Long teacherId;

    private String classroom;

    /** 本节主题 */
    private String topic;

    /** 0 待上 1 已上 2 已取消 */
    private Integer status;

    private String remark;
}
