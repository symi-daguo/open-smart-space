/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceBindInstanceReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceProjectOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SpaceTreeRespVO;
import cn.iocoder.yudao.module.saas.service.iot.SpaceService;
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
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 部署空间树
 *
 * 页面结构是「左边一棵树 + 右边详情」，所以 tree 接口一次返回整棵树（不再分页）：
 * 空间是配置数据，一个项目几十个节点，分页反而让树拼不起来。
 */
@Tag(name = "管理后台 - 部署空间")
@RestController
@RequestMapping("/saas/iot/space")
@Validated
public class SpaceController {

    @Resource
    private SpaceService spaceService;

    @GetMapping("/tree")
    @Operation(summary = "获得空间树", description = "按项目返回整棵树，节点带直属实例数 / 设备数")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:space:query')")
    public CommonResult<List<SpaceTreeRespVO>> getSpaceTree(@RequestParam("projectId") Long projectId) {
        return success(spaceService.getSpaceTree(projectId));
    }

    @GetMapping("/list")
    @Operation(summary = "获得空间扁平列表", description = "带 path / level / parentId，供表格与级联选择器使用")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:space:query')")
    public CommonResult<List<SpaceRespVO>> getSpaceList(@RequestParam("projectId") Long projectId) {
        return success(spaceService.getSpaceList(projectId));
    }

    @GetMapping("/get")
    @Operation(summary = "获得空间详情")
    @Parameter(name = "id", description = "空间编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:space:query')")
    public CommonResult<SpaceRespVO> getSpace(@RequestParam("id") Long id) {
        return success(spaceService.getSpace(id));
    }

    @PostMapping("/create")
    @Operation(summary = "创建空间", description = "path / level 由后端按父级计算，前端传了也会被忽略")
    @PreAuthorize("@ss.hasPermission('saas:iot:space:create')")
    public CommonResult<Long> createSpace(@Valid @RequestBody SpaceSaveReqVO createReqVO) {
        return success(spaceService.createSpace(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改空间", description = "改父级时会递归重算整棵子树的 path 与 level")
    @PreAuthorize("@ss.hasPermission('saas:iot:space:update')")
    public CommonResult<Boolean> updateSpace(@Valid @RequestBody SpaceSaveReqVO updateReqVO) {
        spaceService.updateSpace(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除空间", description = "有子空间或挂着 HA 实例时不允许删除")
    @Parameter(name = "id", description = "空间编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:space:delete')")
    public CommonResult<Boolean> deleteSpace(@RequestParam("id") Long id) {
        spaceService.deleteSpace(id);
        return success(true);
    }

    @PutMapping("/bind-instance")
    @Operation(summary = "绑定 HA 实例", description = "spaceId 为空表示挂在项目级（整店一个 HA 管全场）")
    @PreAuthorize("@ss.hasPermission('saas:iot:space:bind')")
    public CommonResult<Boolean> bindInstance(@Valid @RequestBody SpaceBindInstanceReqVO reqVO) {
        spaceService.bindInstance(reqVO);
        return success(true);
    }

    @GetMapping("/instances")
    @Operation(summary = "获得空间下的 HA 实例",
            description = "传 spaceId 时返回该空间（含子孙）下的实例；只传 projectId 时返回项目全部实例（含项目级）")
    @Parameter(name = "spaceId", description = "空间编号，与 projectId 二选一")
    @Parameter(name = "projectId", description = "项目编号，spaceId 为空时生效")
    @PreAuthorize("@ss.hasPermission('saas:iot:space:query')")
    public CommonResult<List<Map<String, Object>>> getSpaceInstances(
            @RequestParam(value = "spaceId", required = false) Long spaceId,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return success(spaceService.getSpaceInstances(spaceId, projectId));
    }

    @GetMapping("/instance-summary")
    @Operation(summary = "获得空间实例汇总",
            description = "每个空间挂了几台实例、几台设备（含子孙）；用于「点一层看整层」")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:space:query')")
    public CommonResult<List<SpaceRespVO>> getInstanceSummary(@RequestParam("projectId") Long projectId) {
        return success(spaceService.getInstanceSummary(projectId));
    }

    @GetMapping("/project-overview")
    @Operation(summary = "获得项目空间概览",
            description = "空间数（按类型分）、实例数、设备数、未装 HA 的房间数")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:space:overview')")
    public CommonResult<SpaceProjectOverviewRespVO> getProjectOverview(@RequestParam("projectId") Long projectId) {
        return success(spaceService.getProjectOverview(projectId));
    }

}
