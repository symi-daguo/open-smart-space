/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.edu;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 教育 - 班级（开课期次）DO
 */
@TableName("edu_class")
@Data
@EqualsAndHashCode(callSuper = true)
public class EduClassDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String code;
    private String name;
    /** 关联课程 edu_course.id */
    private Long courseId;
    /**
     * 主讲讲师 edu_teacher.id
     *
     * <p>updateStrategy = ALWAYS：MyBatis-Plus 默认 NOT_NULL，把讲师从下拉里清空后
     * 传 null 不会生成 SET teacher_id = NULL，界面上显示"未定"、库里还挂着旧讲师。
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long teacherId;
    private LocalDate startDate;
    private LocalDate endDate;
    private String classroom;
    /** 名额上限，0 表示不限 */
    private Integer capacity;
    /** 已报名人数，报名审核通过时 +1 */
    private Integer enrolled;
    private BigDecimal fee;
    /** 0 未开 1 招生中 2 已满 3 进行中 4 已结课 */
    private Integer status;
    private String remark;
}
