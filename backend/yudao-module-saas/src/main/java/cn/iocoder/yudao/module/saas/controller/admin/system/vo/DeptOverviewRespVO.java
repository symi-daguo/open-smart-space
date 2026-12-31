/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 组织架构概览 Response VO")
@Data
public class DeptOverviewRespVO {

    @Schema(description = "部门总数", example = "12")
    private Long deptCount;

    @Schema(description = "启用状态的员工总数", example = "86")
    private Long userCount;

    @Schema(description = "未分配部门的员工数", example = "3")
    private Long unassignedUserCount;

    /**
     * 当前登录人的数据范围，前端据此决定「新增/删除部门」按钮是否可点。
     *
     * 只有 ALL（超管）才允许改组织树：组织树是全租户共享的一套结构，
     * 门店店长改上级会直接改变所有门店的数据可见范围，属于越权。
     */
    @Schema(description = "当前数据范围：1 全部 2 本部门及下级 3 仅本人", example = "2")
    private Integer dataScope;

    @Schema(description = "数据范围文案", example = "本部门及下级")
    private String dataScopeLabel;

    @Schema(description = "当前登录人所属部门编号")
    private Long deptId;
}
