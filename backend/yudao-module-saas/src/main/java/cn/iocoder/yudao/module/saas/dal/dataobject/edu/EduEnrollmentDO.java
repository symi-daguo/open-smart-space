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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 教育 - 报名（学员 ↔ 班级）DO
 *
 * 这张表是教育链的连接点：edu_student 与 edu_class 通过它多对多关联，
 * 已报名人数（edu_class.enrolled）由报名审核通过 / 取消来维护。
 */
@TableName("edu_enrollment")
@Data
@EqualsAndHashCode(callSuper = true)
public class EduEnrollmentDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 学员 edu_student.id */
    private Long studentId;
    /** 班级 edu_class.id */
    private Long classId;
    private LocalDateTime enrollTime;
    private BigDecimal fee;
    private BigDecimal paidAmount;
    /** 0 未付 1 部分 2 已付 3 已退 */
    private Integer payStatus;
    /** 0 待审 1 通过 2 驳回 3 取消 */
    private Integer status;
    private String remark;
}
