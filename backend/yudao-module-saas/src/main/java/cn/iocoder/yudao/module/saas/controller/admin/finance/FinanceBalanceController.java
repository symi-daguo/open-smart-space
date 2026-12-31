/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceArchiveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceArchiveRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceStatisticsRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceBalanceDO;
import cn.iocoder.yudao.module.saas.service.finance.FinanceBalanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 结存归档")
@RestController
@RequestMapping("/saas/finance/balance")
@Validated
public class FinanceBalanceController {

    @Resource
    private FinanceBalanceService financeBalanceService;

    @GetMapping("/page")
    @Operation(summary = "获得结存归档分页")
    @PreAuthorize("@ss.hasPermission('saas:finance:balance:query')")
    public CommonResult<PageResult<FinanceBalanceRespVO>> getBalancePage(@Valid FinanceBalancePageReqVO pageReqVO) {
        // Service 已返回 VO（含现算值与差额，这两组字段不落库、查不出来），
        // 这里不能再 BeanUtils.toBean 一次 —— 二次转换会把 Service 算好的值全部清空。
        return success(financeBalanceService.getBalancePage(pageReqVO));
    }

    @PostMapping("/archive")
    @Operation(summary = "按账期归档", description = "同一部门同一账期已归档时覆盖旧快照；账期未结束时返回提示语")
    @PreAuthorize("@ss.hasPermission('saas:finance:balance:archive')")
    public CommonResult<FinanceBalanceArchiveRespVO> archiveBalance(@Valid @RequestBody FinanceBalanceArchiveReqVO reqVO) {
        return success(financeBalanceService.archiveBalance(reqVO));
    }

    @PostMapping("/re-archive")
    @Operation(summary = "重新归档", description = "按当前凭证重算并覆盖已有快照，用于修正归档值与账目不一致")
    @PreAuthorize("@ss.hasPermission('saas:finance:balance:archive')")
    public CommonResult<FinanceBalanceArchiveRespVO> reArchiveBalance(@Valid @RequestBody FinanceBalanceArchiveReqVO reqVO) {
        return success(financeBalanceService.reArchiveBalance(reqVO));
    }

    @PostMapping("/unarchive")
    @Operation(summary = "取消归档",
            description = "把归档行状态改回未归档，使该账期可以补录凭证；补录完需重新归档。归档行不删除，保留审计痕迹")
    @PreAuthorize("@ss.hasPermission('saas:finance:balance:archive')")
    public CommonResult<Boolean> unarchiveBalance(@Valid @RequestBody FinanceBalanceArchiveReqVO reqVO) {
        financeBalanceService.unarchiveBalance(reqVO);
        return success(true);
    }

    @GetMapping("/check")
    @Operation(summary = "结存对账", description = "返回归档值 / 按凭证现算值 / 两者差异，四项差异全为 0 表示一致")
    @Parameter(name = "period", description = "账期 YYYY-MM", required = true, example = "yyyy-MM")
    @Parameter(name = "deptId", description = "部门编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:finance:balance:query')")
    public CommonResult<FinanceBalanceCheckRespVO> checkBalance(
            @RequestParam("period") String period,
            @RequestParam("deptId") Long deptId) {
        return success(financeBalanceService.checkBalance(deptId, period));
    }

    @GetMapping("/summary")
    @Operation(summary = "获得账期汇总", description = "归档前预览该账期的收入/支出/结存/笔数")
    @Parameter(name = "period", description = "账期 YYYY-MM", required = true, example = "yyyy-MM")
    @PreAuthorize("@ss.hasPermission('saas:finance:balance:query')")
    public CommonResult<FinanceStatisticsRespVO> getBalanceSummary(
            @RequestParam("period") String period,
            @Parameter(name = "deptId", description = "部门编号，不传则汇总全部部门")
            @RequestParam(value = "deptId", required = false) Long deptId) {
        return success(financeBalanceService.getBalanceSummary(period, deptId));
    }
}
