/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system.dto;

import lombok.Data;

/**
 * 组织树节点查询结果（system_dept + 统计列）
 *
 * 不是 DO：{@code userCount} / {@code childCount} 是聚合出来的列，库里没有。
 * 单独一个类而不是塞进 DeptDO，是为了不让人误以为 dept 表有这两个字段。
 */
@Data
public class DeptNodeDTO {

    private Long id;
    private String name;
    private Long parentId;
    private Integer sort;
    private Long leaderUserId;
    private String phone;
    private String email;
    private Integer status;

    /** 直属本部门的员工数（不含下级部门） */
    private Long userCount;

    /** 直属下级部门数 */
    private Long childCount;
}
