/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantBatchReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantSaveReqVO;
import cn.iocoder.yudao.module.saas.service.iot.InstanceGrantService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - HA 实例账号授权
 *
 * 授权管的是「哪个人能看哪台 HA」，和角色权限是两个维度：
 *   角色权限决定「能不能进 IoT 模块」，实例授权决定「进去之后能看到哪几台」。
 * 两个都要满足，缺一不可。
 */
@Tag(name = "管理后台 - HA 实例账号授权")
@RestController
@RequestMapping("/saas/iot/grant")
@Validated
public class GrantController {

    @Resource
    private InstanceGrantService instanceGrantService;

    @PostMapping("/create")
    @Operation(summary = "创建实例授权")
    @PreAuthorize("@ss.hasPermission('saas:iot:grant:create')")
    public CommonResult<Long> createGrant(@Valid @RequestBody GrantSaveReqVO createReqVO) {
        return success(instanceGrantService.createGrant(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改实例授权", description = "改级别或到期时间；到期时间传 null 表示改为长期有效")
    @PreAuthorize("@ss.hasPermission('saas:iot:grant:update')")
    public CommonResult<Boolean> updateGrant(@Valid @RequestBody GrantSaveReqVO updateReqVO) {
        instanceGrantService.updateGrant(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除实例授权")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:grant:delete')")
    public CommonResult<Boolean> deleteGrant(@RequestParam("id") Long id) {
        instanceGrantService.deleteGrant(id);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得实例授权分页")
    @PreAuthorize("@ss.hasPermission('saas:iot:grant:query')")
    public CommonResult<PageResult<GrantRespVO>> getGrantPage(@Valid GrantPageReqVO pageReqVO) {
        return success(instanceGrantService.getGrantPage(pageReqVO));
    }

    @GetMapping("/list-by-instance")
    @Operation(summary = "获得某实例的授权列表", description = "含已过期记录，用 expired 区分")
    @Parameter(name = "instanceId", description = "HA 实例编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:grant:query')")
    public CommonResult<List<GrantRespVO>> getGrantListByInstance(@RequestParam("instanceId") Long instanceId) {
        return success(instanceGrantService.getGrantListByInstance(instanceId));
    }

    @GetMapping("/list-by-user")
    @Operation(summary = "获得某账号的授权列表", description = "含已过期记录，用 expired 区分")
    @Parameter(name = "userId", description = "账号编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:grant:query')")
    public CommonResult<List<GrantRespVO>> getGrantListByUser(@RequestParam("userId") Long userId) {
        return success(instanceGrantService.getGrantListByUser(userId));
    }

    @PostMapping("/batch")
    @Operation(summary = "批量授权",
            description = "按项目（展开成该项目下所有实例）或按实例勾选，给多个账号授同一个级别；"
                    + "已存在的授权直接更新级别，不报重复")
    @PreAuthorize("@ss.hasPermission('saas:iot:grant:batch')")
    public CommonResult<Integer> batchGrant(@Valid @RequestBody GrantBatchReqVO batchReqVO) {
        return success(instanceGrantService.batchGrant(batchReqVO));
    }

    @GetMapping("/check")
    @Operation(summary = "探测当前用户对某实例的权限",
            description = "给前端隐藏按钮用；真正的校验在各接口的 @PreAuthorize 和 Service 里")
    @Parameter(name = "instanceId", description = "HA 实例编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:grant:mine')")
    public CommonResult<GrantCheckRespVO> check(@RequestParam("instanceId") Long instanceId) {
        return success(instanceGrantService.check(instanceId));
    }

}
