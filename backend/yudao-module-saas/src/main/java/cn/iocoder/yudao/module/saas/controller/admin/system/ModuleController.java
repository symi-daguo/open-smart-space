/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.ModuleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.ModuleUpdateReqVO;
import cn.iocoder.yudao.module.saas.service.system.ModuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 板块管理：开关、排序、恢复默认。
 *
 * <p>权限沿用菜单管理的权限：板块开关本质就是「哪些菜单露出、哪些接口开放」，
 * 单独再造一套 saas:module:* 只会让客户的多角色配置更复杂。
 */
@Tag(name = "管理后台 - 板块管理")
@RestController
@RequestMapping("/saas/module")
public class ModuleController {

    @Resource
    private ModuleService moduleService;

    @GetMapping("/list")
    @Operation(summary = "获得板块清单与当前开关",
            description = "任何登录用户都可读：前端要用它过滤菜单；只含板块名称与开关，不含业务数据")
    public CommonResult<List<ModuleRespVO>> getModuleList() {
        return success(moduleService.getModuleList());
    }

    @PutMapping("/update")
    @Operation(summary = "修改板块开关或排序")
    @PreAuthorize("@ss.hasPermission('system:menu:update')")
    public CommonResult<Boolean> updateModule(@Valid @RequestBody ModuleUpdateReqVO reqVO) {
        moduleService.updateModule(reqVO);
        return success(true);
    }

    @PostMapping("/reset")
    @Operation(summary = "恢复默认开关")
    @PreAuthorize("@ss.hasPermission('system:menu:update')")
    public CommonResult<Boolean> resetModules() {
        moduleService.resetModules();
        return success(true);
    }
}