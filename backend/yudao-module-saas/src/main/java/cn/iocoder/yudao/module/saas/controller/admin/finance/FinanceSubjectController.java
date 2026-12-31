/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceSubjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceSubjectSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceSubjectDO;
import cn.iocoder.yudao.module.saas.service.finance.FinanceSubjectService;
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
 * 收支科目 Controller
 *
 * 权限点独立（saas:finance:subject:*）而不是复用凭证的：
 * 维护科目是「改规则」，登记凭证是「记账」，两者不该是同一个角色。
 *
 * 不分页：科目是配置表，量级永远是个位数到几十条，前端要拼两级树，
 * 分页反而会把父子拆到两页。
 */
@Tag(name = "管理后台 - 收支科目")
@RestController
@RequestMapping("/saas/finance/subject")
@Validated
public class FinanceSubjectController {

    @Resource
    private FinanceSubjectService financeSubjectService;

    @GetMapping("/tree")
    @Operation(summary = "获得收支科目树", description = "两级树，含停用项（停用项要看得到才启得回来）")
    @PreAuthorize("@ss.hasPermission('saas:finance:subject:query')")
    public CommonResult<List<FinanceSubjectRespVO>> getSubjectTree() {
        return success(financeSubjectService.getSubjectTree());
    }

    @GetMapping("/list-all-simple")
    @Operation(summary = "获得收支科目精简列表",
            description = "只返回启用项，供凭证表单的收支类别下拉使用；字典为空时返回内置科目")
    @Parameter(name = "direction", description = "方向：1 收入 2 支出；不传返回全部")
    @PreAuthorize("@ss.hasPermission('saas:finance:subject:query')")
    public CommonResult<List<FinanceSubjectDO>> getSubjectSimpleList(
            @RequestParam(value = "direction", required = false) Integer direction) {
        return success(financeSubjectService.getSubjectOptions(direction));
    }

    @PostMapping("/create")
    @Operation(summary = "新增收支科目", description = "新增项一律非内置，可删除（未被凭证使用且无子科目时）")
    @PreAuthorize("@ss.hasPermission('saas:finance:subject:create')")
    public CommonResult<Long> createSubject(@Valid @RequestBody FinanceSubjectSaveReqVO createReqVO) {
        return success(financeSubjectService.createSubject(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改收支科目", description = "内置科目的编码不允许修改（历史凭证按编码归类）")
    @PreAuthorize("@ss.hasPermission('saas:finance:subject:update')")
    public CommonResult<Boolean> updateSubject(@Valid @RequestBody FinanceSubjectSaveReqVO updateReqVO) {
        financeSubjectService.updateSubject(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除收支科目", description = "内置项、有子科目、已被凭证使用的都会被拒绝，请改用停用")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:finance:subject:delete')")
    public CommonResult<Boolean> deleteSubject(@RequestParam("id") Long id) {
        financeSubjectService.deleteSubject(id);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启用 / 停用收支科目", description = "内置科目只能停用不能删除，就是这个入口")
    @PreAuthorize("@ss.hasPermission('saas:finance:subject:update')")
    public CommonResult<Boolean> updateSubjectStatus(
            @Parameter(name = "id", description = "编号", required = true) @RequestParam("id") Long id,
            @Parameter(name = "status", description = "0 启用 1 停用", required = true)
            @RequestParam("status") Integer status) {
        financeSubjectService.updateStatus(id, status);
        return success(true);
    }

}
