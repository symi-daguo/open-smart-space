/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.EffectivePermissionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.GrantCandidateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.UserGrantRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.UserGrantSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.UserOptionRespVO;
import cn.iocoder.yudao.module.saas.service.system.UserGrantQueryService;
import cn.iocoder.yudao.module.saas.service.system.UserGrantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 员工个体授权
 *
 * <h3>它补的是哪块能力</h3>
 * 底座的授权只有「用户 → 角色 → 菜单」。想让店长临时看财务报表，只能给他整个「财务」角色，
 * 把付款单、成本、导出一起开出去；想让他**别看成本**，只能删角色，连该有的权限一起没了。
 * 这里提供角色之外的第三种状态：对某一个人额外授予 / 显式拒绝某个按钮权限，
 * 且显式拒绝优先于角色。
 *
 * <h3>权限点</h3>
 * 查询用 {@code saas:system:user-grant:query}，授予 / 撤销分别用
 * {@code :grant} / {@code :revoke} —— 「能核对」和「能改」不是同一批人。
 *
 * <h3>生效范围</h3>
 * 授予的权限走的是底座 {@code PermissionServiceImpl#hasAnyPermissions}，
 * 所以对**所有** {@code @ss.hasPermission} 保护的接口生效，不只是本模块。
 */
@Tag(name = "管理后台 - 员工个体授权")
@RestController
@RequestMapping("/saas/system/user-grant")
@Validated
public class UserGrantController {

    @Resource
    private UserGrantService userGrantService;
    @Resource
    private UserGrantQueryService userGrantQueryService;

    @GetMapping("/user-options")
    @Operation(summary = "获得员工下拉列表", description = "授权页左侧栏用；只读四个字段，不依赖 system:user:list 权限")
    @Parameter(name = "keyword", description = "账号 / 姓名 / 手机号关键字")
    @PreAuthorize("@ss.hasPermission('saas:system:user-grant:query')")
    public CommonResult<List<UserOptionRespVO>> getUserOptions(
            @RequestParam(value = "keyword", required = false) String keyword) {
        return success(userGrantQueryService.getUserOptions(keyword));
    }

    @GetMapping("/list")
    @Operation(summary = "获得该员工的个体授权列表", description = "含已过期记录，过期项 expired=true")
    @Parameter(name = "userId", description = "员工编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:user-grant:query')")
    public CommonResult<List<UserGrantRespVO>> getGrantList(@RequestParam("userId") Long userId) {
        return success(userGrantService.getGrantList(userId));
    }

    @GetMapping("/candidates")
    @Operation(summary = "获得可授予的权限树",
            description = "system_menu 里 type=3 的按钮；节点上标出「角色已带来」与「已配置个体授权」")
    @Parameter(name = "userId", description = "员工编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:user-grant:query')")
    public CommonResult<List<GrantCandidateRespVO>> getCandidates(@RequestParam("userId") Long userId) {
        return success(userGrantQueryService.getCandidates(userId));
    }

    @PostMapping("/grant")
    @Operation(summary = "批量授予 / 显式拒绝", description = "同一权限对同一人只有一条记录，重复提交是改这条")
    @PreAuthorize("@ss.hasPermission('saas:system:user-grant:grant')")
    public CommonResult<Boolean> grant(@Valid @RequestBody UserGrantSaveReqVO reqVO) {
        userGrantService.grant(reqVO);
        return success(true);
    }

    @DeleteMapping("/revoke")
    @Operation(summary = "撤销一条个体授权", description = "逻辑删除，保留行以便追溯")
    @Parameter(name = "userId", description = "员工编号", required = true)
    @Parameter(name = "menuId", description = "权限点编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:user-grant:revoke')")
    public CommonResult<Boolean> revoke(@RequestParam("userId") Long userId,
                                        @RequestParam("menuId") Long menuId) {
        userGrantService.revoke(userId, menuId);
        return success(true);
    }

    @GetMapping("/effective")
    @Operation(summary = "获得该员工最终生效的权限串",
            description = "角色 + 个体授予 - 显式拒绝；口径与后端鉴权一致，供管理员核对")
    @Parameter(name = "userId", description = "员工编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:user-grant:query')")
    public CommonResult<EffectivePermissionRespVO> getEffective(@RequestParam("userId") Long userId) {
        return success(userGrantQueryService.getEffective(userId));
    }

}
