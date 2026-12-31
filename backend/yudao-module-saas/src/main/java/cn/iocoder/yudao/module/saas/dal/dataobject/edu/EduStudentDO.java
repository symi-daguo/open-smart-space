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
import java.time.LocalDate;

/**
 * 教育 - 学员 DO
 */
@TableName("edu_student")
@Data
@EqualsAndHashCode(callSuper = true)
public class EduStudentDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 学员编号，如 XY202611060001 */
    private String code;
    private String name;
    private String phone;
    /** 0 未知 1 男 2 女 */
    private Integer gender;
    private LocalDate birthday;
    private String avatar;
    /** 来源：转介绍 / 线上 / 门店 */
    private String source;
    private String company;
    private String position;
    /** 等级 1-3 */
    private Integer level;
    /** 累计购买课时 */
    private BigDecimal totalHours;
    /** 已消耗课时 */
    private BigDecimal consumedHours;
    /** 0 潜在 1 在读 2 结业 3 流失 */
    private Integer status;
    private String remark;
}
