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
 * 项目 DO
 *
 * 一行是一个「已签约、要进场施工」的项目，是施工矩阵（prj_task）的父实体。
 *
 * 与客户的关系：客户是「人」，项目是「这单活」。
 * 同一个客户可能有多期项目（一期 / 二期），所以 customer_id 不是唯一键。
 *
 * 与方案的关系：plan_id 指向报价方案。施工范围以方案里的产品清单为准，
 * 但项目本身不冗余存方案金额 —— 方案改价时项目金额要跟着变。
 */
@TableName("prj_project")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 部门编号（数据权限锚点：总部 / 区域 / 门店） */
    private Long deptId;

    /** 项目编号，如 XM202610280001，创建时自动生成，不允许前端改写 */
    private String projectNo;

    /** 项目名称，如「大锅小区 3-1801 全屋智能」 */
    private String name;

    /** 关联客户 */
    private Long customerId;
    /** 关联报价方案 */
    private Long planId;
    /** 关联合同 */
    private Long contractId;
    /** 冗余的合同编号（列表页直接展示，点进去再按 contractId 查合同详情） */
    private String contractNo;
    /** 签约完成时间；月度签约数按它统计 */
    private LocalDateTime signTime;
    /**
     * 签约状态：1 未签约 2 签约中 3 已签约
     *
     * 「是否签过」的硬判据是 {@link #contractId} 是否为 null，不是这一列：
     * 并发占位走的是 {@code UPDATE ... WHERE contract_id IS NULL}，
     * 若拿 sign_status 当判据，两个请求会同时读到 1 而都通过校验。
     */
    private Integer signStatus;
    /** 施工模板（决定 8 个阶段叫什么、有哪些操作） */
    private Long templateId;
    /** 项目经理，创建时作为 40 条任务的默认负责人 */
    private Long managerId;

    /** 状态：1 待开工 2 施工中 3 已完成 4 已作废 */
    private Integer status;

    /** 计划开工日 */
    private LocalDate startDate;
    /** 计划完工日 */
    private LocalDate planEndDate;
    /** 施工地址 */
    private String address;

    /** 乐观锁版本号（预留，供后续并发保存使用） */
    private Integer revision;
}
