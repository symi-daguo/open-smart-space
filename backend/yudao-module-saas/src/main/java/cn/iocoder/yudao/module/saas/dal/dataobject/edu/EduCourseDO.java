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
 * 教育 - 课程 DO
 *
 * 主站自有业务：一门课（如「智能家居方案设计实战」），下面挂班级（edu_class）与课时。
 * 继承 TenantBaseDO：tenant_id 由框架自动拼 WHERE，业务代码不用关心。
 */
@TableName("edu_course")
@Data
@EqualsAndHashCode(callSuper = true)
public class EduCourseDO extends TenantBaseDO {

    /** 编号，雪花算法生成 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 课程编码，如 KC202611060001 */
    private String code;
    /** 课程名称 */
    private String name;
    /** 封面图 URL */
    private String cover;
    /** 分类（如 方案设计 / 施工交付 / 门店经营） */
    private String category;
    /** 难度：1 入门 2 进阶 3 高级 */
    private Integer level;
    /** 一句话简介 */
    private String summary;
    /** 课程大纲（富文本或纯文本） */
    private String outline;
    /** 总课时（小时） */
    private BigDecimal durationHours;
    /** 标准价 */
    private BigDecimal price;
    /** 状态：0 草稿 1 上架 2 下架 */
    private Integer status;
    /** 排序（越小越前） */
    private Integer sort;
}
