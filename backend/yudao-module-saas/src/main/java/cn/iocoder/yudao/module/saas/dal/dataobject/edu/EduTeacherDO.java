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

/**
 * 教育 - 讲师 DO
 */
@TableName("edu_teacher")
@Data
@EqualsAndHashCode(callSuper = true)
public class EduTeacherDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    private String avatar;
    private String phone;
    /** 职称 / 头衔 */
    private String title;
    /** 擅长领域，逗号分隔 */
    private String expertise;
    private String intro;
    /** 课时费 */
    private BigDecimal hourlyRate;
    /** 累计排课时数 */
    private BigDecimal totalHours;
    /** 0 停用 1 启用 */
    private Integer status;
    private Integer sort;
}
