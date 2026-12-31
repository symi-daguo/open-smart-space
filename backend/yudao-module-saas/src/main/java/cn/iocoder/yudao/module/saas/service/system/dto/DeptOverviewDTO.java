/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system.dto;

import lombok.Data;

/**
 * 组织架构页顶部三个指标
 *
 * 「未分配部门」单独一个指标，是因为它是最容易出事的一个：
 * 没挂部门的账号在数据范围里走「放行」分支（见 DeptScopeUtils），
 * 不显式显示出来，运维永远不会发现有人没挂部门。
 */
@Data
public class DeptOverviewDTO {

    /** 部门总数（不含已删除） */
    private Long deptCount;

    /** 启用状态的员工总数 */
    private Long userCount;

    /** 启用状态但没挂部门的员工数（dept_id 为 NULL 或 0） */
    private Long unassignedUserCount;
}
