/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.commission;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.commission.vo.CommissionRuleSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.commission.vo.CommissionSettlementCreateReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionRuleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionSettlementDO;
import cn.iocoder.yudao.module.saas.service.commission.CommissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Tag(name = "管理后台 - 销售提成")
@RestController
@RequestMapping("/saas/finance/commission")
@Validated
public class CommissionController {

    @Resource private CommissionService commissionService;

    @GetMapping("/rule/list")
    @Operation(summary = "获得提成规则列表")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:query')")
    public CommonResult<List<CommissionRuleDO>> listRules(@RequestParam(value = "deptId", required = false) Long deptId) {
        return success(commissionService.listRules(deptId));
    }

    @PostMapping("/rule/save")
    @Operation(summary = "保存提成规则")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:update')")
    public CommonResult<Long> saveRule(@Valid @RequestBody CommissionRuleSaveReqVO reqVO) {
        return success(commissionService.saveRule(reqVO));
    }

    @DeleteMapping("/rule/delete")
    @Operation(summary = "删除提成规则")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:delete')")
    public CommonResult<Boolean> deleteRule(@RequestParam("id") Long id) {
        commissionService.deleteRule(id);
        return success(true);
    }

    @GetMapping("/preview")
    @Operation(summary = "预览提成结算")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:query')")
    public CommonResult<Map<String, Object>> preview(
            @RequestParam(value = "ruleId", required = false) Long ruleId,
            @RequestParam("beginTime") @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND) LocalDateTime beginTime,
            @RequestParam("endTime") @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND) LocalDateTime endTime,
            @RequestParam(value = "deptId", required = false) Long deptId) {
        return success(commissionService.preview(ruleId, beginTime, endTime, deptId));
    }

    @PostMapping("/settlement/create")
    @Operation(summary = "生成提成结算单")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:create')")
    public CommonResult<Long> createSettlement(@Valid @RequestBody CommissionSettlementCreateReqVO reqVO) {
        return success(commissionService.createSettlement(reqVO));
    }

    @GetMapping("/settlement/page")
    @Operation(summary = "获得提成结算单分页")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:query')")
    public CommonResult<PageResult<CommissionSettlementDO>> pageSettlements(
            @Valid PageParam page,
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "deptId", required = false) Long deptId) {
        return success(commissionService.pageSettlements(page, status, keyword, deptId));
    }

    @GetMapping("/settlement/get")
    @Operation(summary = "获得提成结算单详情")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:query')")
    public CommonResult<Map<String, Object>> getSettlement(@RequestParam("id") Long id) {
        return success(commissionService.getSettlement(id));
    }

    @PutMapping("/settlement/confirm")
    @Operation(summary = "确认提成结算单")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:update')")
    public CommonResult<Boolean> confirmSettlement(@Parameter(name = "id") @RequestParam("id") Long id) {
        commissionService.confirmSettlement(id);
        return success(true);
    }

    @DeleteMapping("/settlement/delete")
    @Operation(summary = "删除草稿提成结算单")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:delete')")
    public CommonResult<Boolean> deleteSettlement(@RequestParam("id") Long id) {
        commissionService.deleteSettlement(id);
        return success(true);
    }
}
