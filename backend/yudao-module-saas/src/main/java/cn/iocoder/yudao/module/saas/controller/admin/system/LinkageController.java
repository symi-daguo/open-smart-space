/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.LinkageRuleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.LinkageRuleUpdateReqVO;
import cn.iocoder.yudao.module.saas.service.linkage.LinkageRuleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 板块联动规则配置
 *
 * <p>挂在 /saas/module 下而不是新开一个 /saas/linkage：
 * 联动开关和板块开关是同一件事的两面（「哪些板块开着、板块之间怎么联动」），
 * 复用板块管理的权限与路径，不额外占一个左侧菜单。
 */
@Tag(name = "管理后台 - 板块联动规则")
@RestController
@RequestMapping("/saas/module/linkage")
public class LinkageController {

    @Resource
    private LinkageRuleService linkageRuleService;

    @GetMapping("/list")
    @Operation(summary = "获得板块联动规则清单与当前开关",
            description = "任何登录用户都可读：前端板块管理页展示用，只含规则定义与最近一次触发结果")
    public CommonResult<List<LinkageRuleRespVO>> getRuleList() {
        return success(linkageRuleService.getRuleList());
    }

    @PutMapping("/update")
    @Operation(summary = "修改板块联动规则开关 / 自动建单售后类型")
    @PreAuthorize("@ss.hasPermission('system:menu:update')")
    public CommonResult<Boolean> updateRule(@Valid @RequestBody LinkageRuleUpdateReqVO reqVO) {
        linkageRuleService.updateRule(reqVO);
        return success(true);
    }
}