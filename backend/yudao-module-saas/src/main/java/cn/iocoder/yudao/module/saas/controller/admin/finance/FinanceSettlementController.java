/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceSettlementMethodSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceSettlementMethodDO;
import cn.iocoder.yudao.module.saas.service.finance.FinanceSettlementService;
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
 * 结算方式 Controller
 *
 * 返回 DO 而不是另建 RespVO：字段与表一一对应，没有派生字段，
 * 多一层 VO 只是多一个要同步改的地方（出入库类型也是这么做的）。
 */
@Tag(name = "管理后台 - 结算方式")
@RestController
@RequestMapping("/saas/finance/settlement")
@Validated
public class FinanceSettlementController {

    @Resource
    private FinanceSettlementService financeSettlementService;

    @GetMapping("/list")
    @Operation(summary = "获得结算方式列表", description = "含停用项，配置页用")
    @PreAuthorize("@ss.hasPermission('saas:finance:settlement:query')")
    public CommonResult<List<FinanceSettlementMethodDO>> getSettlementList() {
        return success(financeSettlementService.getList());
    }

    @GetMapping("/list-all-simple")
    @Operation(summary = "获得结算方式精简列表",
            description = "只返回启用项，供凭证表单的收付方式下拉使用；字典为空时返回内置 6 种")
    @PreAuthorize("@ss.hasPermission('saas:finance:settlement:query')")
    public CommonResult<List<FinanceSettlementMethodDO>> getSettlementSimpleList() {
        return success(financeSettlementService.getSimpleList());
    }

    @PostMapping("/create")
    @Operation(summary = "新增结算方式", description = "编码必须是数字（会写进凭证的收付方式列）；默认项自动唯一")
    @PreAuthorize("@ss.hasPermission('saas:finance:settlement:create')")
    public CommonResult<Long> createSettlement(@Valid @RequestBody FinanceSettlementMethodSaveReqVO createReqVO) {
        return success(financeSettlementService.createMethod(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改结算方式", description = "已被凭证使用的编码不允许修改")
    @PreAuthorize("@ss.hasPermission('saas:finance:settlement:update')")
    public CommonResult<Boolean> updateSettlement(@Valid @RequestBody FinanceSettlementMethodSaveReqVO updateReqVO) {
        financeSettlementService.updateMethod(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除结算方式", description = "默认项与已被凭证使用的项会被拒绝，请改用停用")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:finance:settlement:delete')")
    public CommonResult<Boolean> deleteSettlement(@RequestParam("id") Long id) {
        financeSettlementService.deleteMethod(id);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "启用 / 停用结算方式", description = "默认项不允许停用")
    @PreAuthorize("@ss.hasPermission('saas:finance:settlement:update')")
    public CommonResult<Boolean> updateSettlementStatus(
            @Parameter(name = "id", description = "编号", required = true) @RequestParam("id") Long id,
            @Parameter(name = "status", description = "0 启用 1 停用", required = true)
            @RequestParam("status") Integer status) {
        financeSettlementService.updateStatus(id, status);
        return success(true);
    }

}
