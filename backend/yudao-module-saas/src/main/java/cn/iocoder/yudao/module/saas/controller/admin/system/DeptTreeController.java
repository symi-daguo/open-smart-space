/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptDetailRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptTreeRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptUserRespVO;
import cn.iocoder.yudao.module.saas.enums.DataScopeEnum;
import cn.iocoder.yudao.module.saas.service.system.DeptTreeService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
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
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 组织架构
 *
 * <p>为什么权限点是 {@code saas:system:dept:*} 而不是复用底座的 {@code system:dept:*}：
 * 底座那套是给平台管理员的（跨租户视角），这里是租户内的门店组织树，
 * 两者的授权对象完全不同（租户管理员能改自己的门店树，但改不了平台部门）。
 * 共用一个权限点会导致「给租户管理员放开了平台的部门管理」。
 *
 * <p>查询类接口全部允许 {@code saas:system:dept:query}：
 * 门店店长也需要看「我们这个片区有哪些门店」，只是不能改。
 * 写接口（create/update/delete/move）在菜单里只授给租户管理员。
 */
@Tag(name = "管理后台 - 组织架构")
@RestController
@RequestMapping("/saas/system/dept")
@Validated
public class DeptTreeController {

    @Resource
    private DeptTreeService deptTreeService;

    @GetMapping("/tree")
    @Operation(summary = "获得完整组织树", description = "节点自带直属员工数 / 直属下级数 / 负责人姓名")
    @PreAuthorize("@ss.hasPermission('saas:system:dept:query')")
    public CommonResult<List<DeptTreeRespVO>> getDeptTree() {
        return success(deptTreeService.getDeptTree());
    }

    @GetMapping("/overview")
    @Operation(summary = "组织架构概览", description = "部门数 / 员工数 / 未分配部门人数，附带当前登录人的数据范围")
    @PreAuthorize("@ss.hasPermission('saas:system:dept:query')")
    public CommonResult<DeptOverviewRespVO> getOverview() {
        DeptOverviewRespVO vo = deptTreeService.getOverview();
        // 数据范围不落库、不可被前端篡改：每次实时按角色算出来
        DataScopeEnum scope = DeptScopeUtils.getCurrentScope();
        vo.setDataScope(scope.getValue());
        vo.setDataScopeLabel(scope.getLabel());
        vo.setDeptId(SecurityFrameworkUtils.getLoginUserDeptId());
        return success(vo);
    }

    @GetMapping("/get")
    @Operation(summary = "获得部门详情", description = "含上级名称、面包屑路径、递归下级数、业务引用数")
    @Parameter(name = "id", description = "部门编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:dept:query')")
    public CommonResult<DeptDetailRespVO> getDept(@RequestParam("id") Long id) {
        return success(deptTreeService.getDeptDetail(id));
    }

    @GetMapping("/descendant-ids")
    @Operation(summary = "获得本部门及所有下级部门编号", description = "数据范围调试与前端「按部门筛选」下拉用")
    @Parameter(name = "id", description = "部门编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:dept:query')")
    public CommonResult<Set<Long>> getDescendantIds(@RequestParam("id") Long id) {
        return success(deptTreeService.getScopedDescendantIds(id));
    }

    @GetMapping("/ancestor-path")
    @Operation(summary = "获得部门名称路径", description = "从根到自身，例如 [总部, 示例分公司, 示例门店]")
    @Parameter(name = "id", description = "部门编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:dept:query')")
    public CommonResult<List<String>> getAncestorPath(@RequestParam("id") Long id) {
        return success(deptTreeService.getAncestorPath(id));
    }

    @GetMapping("/users")
    @Operation(summary = "获得部门下的员工列表", description = "只读；不含下级部门的人")
    @Parameter(name = "id", description = "部门编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:dept:query')")
    public CommonResult<List<DeptUserRespVO>> getDeptUsers(@RequestParam("id") Long id) {
        return success(deptTreeService.getDeptUserList(id));
    }

    @PostMapping("/create")
    @Operation(summary = "新增部门")
    @PreAuthorize("@ss.hasPermission('saas:system:dept:create')")
    public CommonResult<Long> createDept(@Valid @RequestBody DeptSaveReqVO reqVO) {
        return success(deptTreeService.createDept(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改部门", description = "只改基本信息；上级变更请走 /move")
    @PreAuthorize("@ss.hasPermission('saas:system:dept:update')")
    public CommonResult<Boolean> updateDept(@Valid @RequestBody DeptSaveReqVO reqVO) {
        deptTreeService.updateDept(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除部门", description = "有下级 / 有员工 / 有业务数据时分别返回不同错误码")
    @Parameter(name = "id", description = "部门编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:dept:delete')")
    public CommonResult<Boolean> deleteDept(@RequestParam("id") Long id) {
        deptTreeService.deleteDept(id);
        return success(true);
    }

    @PutMapping("/move")
    @Operation(summary = "调整上级部门", description = "不能移到自己或自己的下级下面（防成环）")
    @Parameter(name = "id", description = "要移动的部门", required = true)
    @Parameter(name = "parentId", description = "新上级部门，0 表示移到顶层", required = true)
    @PreAuthorize("@ss.hasPermission('saas:system:dept:update')")
    public CommonResult<Boolean> moveDept(@RequestParam("id") Long id,
                                          @RequestParam(value = "parentId", required = false) Long parentId) {
        deptTreeService.moveDept(id, parentId);
        return success(true);
    }
}
