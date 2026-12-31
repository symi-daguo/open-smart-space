/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceFlowRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceReportItemRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceStatisticsRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.VoucherDO;
import cn.iocoder.yudao.module.saas.service.finance.VoucherService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Tag(name = "管理后台 - 收支凭证")
@RestController
@RequestMapping("/saas/finance/voucher")
@Validated
public class VoucherController {

    @Resource
    private VoucherService voucherService;

    @PostMapping("/create")
    @Operation(summary = "登记收入/支出凭证", description = "保存后自动记一笔资金流水")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:create')")
    public CommonResult<Long> createVoucher(@Valid @RequestBody VoucherSaveReqVO createReqVO) {
        return success(voucherService.createVoucher(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改凭证", description = "先冲正旧流水，再按新金额重新记账")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:update')")
    public CommonResult<Boolean> updateVoucher(@Valid @RequestBody VoucherSaveReqVO updateReqVO) {
        voucherService.updateVoucher(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除凭证", description = "流水不删除，写反向流水冲正；凭证置为已冲正后逻辑删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:delete')")
    public CommonResult<Boolean> deleteVoucher(@RequestParam("id") Long id) {
        voucherService.deleteVoucher(id);
        return success(true);
    }

    @PutMapping("/reverse")
    @Operation(summary = "冲正凭证", description = "保留凭证与历史流水，写一条反向流水把账面抵消")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:reverse')")
    public CommonResult<Boolean> reverseVoucher(@RequestParam("id") Long id) {
        voucherService.reverseVoucher(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得凭证", description = "凭证已被删除时仍然返回，带 deleted=true，供流水页回溯来源")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:get')")
    public CommonResult<VoucherRespVO> getVoucher(@RequestParam("id") Long id) {
        VoucherDO voucher = voucherService.getVoucher(id);
        if (voucher == null) {
            // 凭证删除只是逻辑删除 + 写冲正流水，fin_flow 里还留着它的 id。
            // 沿流水点进来时若这里返回 null，用户会看到一张空白页。
            voucher = voucherService.getVoucherIncludeDeleted(id);
        }
        return success(BeanUtils.toBean(voucher, VoucherRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得凭证分页")
    @PreAuthorize("@ss.hasPermission('saas:finance:voucher:query')")
    public CommonResult<PageResult<VoucherRespVO>> getVoucherPage(@Valid VoucherPageReqVO pageReqVO) {
        PageResult<VoucherDO> pageResult = voucherService.getVoucherPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, VoucherRespVO.class));
    }

    @GetMapping("/statistics")
    @Operation(summary = "收支合计", description = "按当前筛选条件合计收入/支出/结余/笔数，已冲正凭证不计入")
    @PreAuthorize("@ss.hasPermission('saas:finance:statistics:query')")
    public CommonResult<FinanceStatisticsRespVO> getVoucherStatistics(@Valid VoucherPageReqVO pageReqVO) {
        return success(voucherService.getVoucherStatistics(pageReqVO));
    }

    @GetMapping("/report/month")
    @Operation(summary = "按月统计收支", description = "报表图表用；不传时间窗时默认最近 12 个月")
    @PreAuthorize("@ss.hasPermission('saas:finance:report:query')")
    public CommonResult<List<FinanceReportItemRespVO>> getMonthReport(
            @Parameter(name = "deptId", description = "部门编号") @RequestParam(value = "deptId", required = false) Long deptId,
            @Parameter(name = "beginTime", description = "开始时间")
            @RequestParam(value = "beginTime", required = false)
            @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND) LocalDateTime beginTime,
            @Parameter(name = "endTime", description = "结束时间")
            @RequestParam(value = "endTime", required = false)
            @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND) LocalDateTime endTime) {
        return success(voucherService.getMonthReport(deptId, beginTime, endTime));
    }

    @GetMapping("/report/project")
    @Operation(summary = "按项目统计收支", description = "报表图表用；项目名称批量回查项目表，查不到才退回项目编号")
    @PreAuthorize("@ss.hasPermission('saas:finance:report:query')")
    public CommonResult<List<FinanceReportItemRespVO>> getProjectReport(
            @Parameter(name = "deptId", description = "部门编号") @RequestParam(value = "deptId", required = false) Long deptId,
            @Parameter(name = "beginTime", description = "开始时间")
            @RequestParam(value = "beginTime", required = false)
            @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND) LocalDateTime beginTime,
            @Parameter(name = "endTime", description = "结束时间")
            @RequestParam(value = "endTime", required = false)
            @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND) LocalDateTime endTime) {
        return success(voucherService.getProjectReport(deptId, beginTime, endTime));
    }

    @GetMapping("/flow-list")
    @Operation(summary = "获得凭证关联的流水", description = "含冲正流水，用于追溯一张凭证的钱怎么进怎么出")
    @Parameter(name = "voucherId", description = "凭证编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:finance:flow:query')")
    public CommonResult<List<FinanceFlowRespVO>> getVoucherFlowList(@RequestParam("voucherId") Long voucherId) {
        return success(BeanUtils.toBean(voucherService.getVoucherFlowList(voucherId), FinanceFlowRespVO.class));
    }
}
