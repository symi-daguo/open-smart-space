/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 最终生效权限 Response VO
 *
 * 给管理员核对用：一个人到底能做什么，不能靠「角色 + 授权」两页自己脑补，
 * 必须有一个地方把合并结果直接摊开。
 *
 * 合并口径与后端鉴权完全一致（{@code PermissionServiceImpl#hasAnyPermissions}）：
 * 角色 → 并入个体授予 → 剔除显式拒绝。
 */
@Schema(description = "管理后台 - 员工最终生效权限 Response VO")
@Data
public class EffectivePermissionRespVO {

    @Schema(description = "员工编号", example = "2")
    private Long userId;

    /**
     * 超管不受个体授权影响：超管走 *:*:*，显式拒绝对他不生效。
     * 前端要显式提示，否则管理员会以为「拒绝了成本，超管就看不到了」。
     */
    @Schema(description = "是否超级管理员（超管无视显式拒绝）", example = "false")
    private Boolean superAdmin;

    @Schema(description = "最终生效的权限串（去重、排序）")
    private List<String> effective;

    @Schema(description = "来自角色的权限")
    private List<Item> fromRole;

    @Schema(description = "个体额外授予且当前有效的权限")
    private List<Item> granted;

    @Schema(description = "显式拒绝且当前有效的权限")
    private List<Item> denied;

    /**
     * 角色给了、但被显式拒绝掉的权限串。
     *
     * 单独列出来是因为「我明明给他配了角色，他怎么用不了」是最常见的工单，
     * 把原因指出来比让人自己比对两张表省事。
     */
    @Schema(description = "角色给了但被显式拒绝掉的权限串")
    private List<String> removedByDeny;

    @Schema(description = "权限明细项")
    @Data
    public static class Item {

        @Schema(description = "权限串", example = "saas:finance:report:query")
        private String permission;

        @Schema(description = "权限点名称", example = "财务报表查询")
        private String menuName;

        @Schema(description = "来源角色名（仅 fromRole 有值）", example = "店长")
        private String roleNames;

    }

}
