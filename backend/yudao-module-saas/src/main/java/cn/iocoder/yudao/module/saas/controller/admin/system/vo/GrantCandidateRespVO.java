/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 可授予权限树节点 Response VO
 *
 * 层级是「目录(type=1) → 菜单(type=2) → 按钮(type=3)」，
 * 只有叶子（按钮）能被勾选；目录/菜单只是为了让人找得到自己的权限在哪个模块下。
 */
@Schema(description = "管理后台 - 可授予权限树节点 Response VO")
@Data
public class GrantCandidateRespVO {

    @Schema(description = "菜单编号", example = "902301")
    private Long id;

    @Schema(description = "名称", example = "财务报表查询")
    private String name;

    @Schema(description = "权限串（只有按钮有）", example = "saas:finance:report:query")
    private String permission;

    @Schema(description = "类型：1 目录 2 菜单 3 按钮", example = "3")
    private Integer type;

    /**
     * 角色是否已经带来这个权限。
     *
     * 前端用它做两件事：
     *   1. 授予模式（grantType=1）下把这类节点置灰 —— 角色已经给了，再授一遍没有意义，
     *      而且会让人误以为「撤销个体授权就能收回权限」（实际收回后角色还在给）；
     *   2. 拒绝模式（grantType=2）下高亮 —— 这才是真正该用「显式拒绝」的场景。
     */
    @Schema(description = "角色是否已经带来该权限", example = "false")
    private Boolean fromRole;

    @Schema(description = "带来该权限的角色名，逗号分隔", example = "店长,财务")
    private String roleNames;

    @Schema(description = "已配置的个体授权类型：1 额外授予 2 显式拒绝，空表示没配", example = "1")
    private Integer grantType;

    @Schema(description = "子节点")
    private List<GrantCandidateRespVO> children;

}
