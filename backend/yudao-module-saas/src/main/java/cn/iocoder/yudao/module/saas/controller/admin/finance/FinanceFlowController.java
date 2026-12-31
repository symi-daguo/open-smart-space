/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceFlowPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceFlowRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceFlowDO;
import cn.iocoder.yudao.module.saas.service.finance.FinanceFlowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 资金流水")
@RestController
@RequestMapping("/saas/finance/flow")
@Validated
public class FinanceFlowController {

    @Resource
    private FinanceFlowService financeFlowService;

    @GetMapping("/page")
    @Operation(summary = "获得资金流水分页", description = "只读账簿；需要更正请到收支登记做冲正")
    @PreAuthorize("@ss.hasPermission('saas:finance:flow:query')")
    public CommonResult<PageResult<FinanceFlowRespVO>> getFlowPage(@Valid FinanceFlowPageReqVO pageReqVO) {
        PageResult<FinanceFlowDO> pageResult = financeFlowService.getFlowPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, FinanceFlowRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "获得资金流水")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:finance:flow:get')")
    public CommonResult<FinanceFlowRespVO> getFlow(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(financeFlowService.getFlow(id), FinanceFlowRespVO.class));
    }
}
