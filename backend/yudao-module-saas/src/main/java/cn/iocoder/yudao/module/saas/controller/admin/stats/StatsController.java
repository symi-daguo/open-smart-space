/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.MemberTaskRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.MemberWorkloadRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCustomerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsDashboardRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsFinanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsProjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsPurchaseRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsQueryReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsStockRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchWidgetRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchWidgetSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchCategoryDetailRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchCalendarRespVO;
import cn.iocoder.yudao.module.saas.service.stats.StatsService;
import cn.iocoder.yudao.module.saas.service.stats.WorkbenchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 数据统计
 *
 * 六个接口全是 GET、全是只读。统计页会被反复打开（老板一天看八次），
 * 里面如果夹一个「顺便重算一下」的动作，就等于拿数据库的稳定性换页面新鲜度。
 *
 * 权限统一用 saas:stats:query：
 * 一个统计接口里同时出现客户、项目、采购、库存、财务五种数据，
 * 拆成五个 query 权限的结果是「给老板配齐要勾五个，漏一个页面就缺一块」，
 * 而能看毛利的人本来就能看收入明细。
 */
@Tag(name = "管理后台 - 数据统计")
@RestController
@RequestMapping("/saas/stats")
@Validated
public class StatsController {

    @Resource
    private StatsService statsService;

    @Resource
    private WorkbenchService workbenchService;
    @Resource
    private cn.iocoder.yudao.module.saas.service.stats.WorkbenchWidgetService workbenchWidgetService;
    @Resource
    private cn.iocoder.yudao.module.saas.service.stats.SaasReminderService saasReminderService;

    @GetMapping("/workbench")
    @Operation(summary = "获得工作台合并视图",
            description = "一次返回今日 4 指标 / 本月 3 指标 / 待办漏斗 / 近 30 天营收回款双线 / 品类占比 / 在建项目 Top10 / 5 条告警。"
                    + "算不出来的块为 null（如没有目标表时的目标完成率），前端显示「—」")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<StatsWorkbenchRespVO> getWorkbench() {
        return success(workbenchService.getWorkbench());
    }

    @GetMapping("/workbench/calendar")
    @Operation(summary = "获得工作台日历",
            description = "按月返回「这天有事」的业务事件：项目开工/计划完工、施工任务开始/结束、"
                    + "派工计划、客户预约、客户待跟进。只返回有事件的天，空白天由前端补")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<WorkbenchCalendarRespVO> getWorkbenchCalendar(
            @RequestParam(value = "year", required = false) Integer year,
            @RequestParam(value = "month", required = false) Integer month) {
        return success(workbenchService.getCalendar(year, month));
    }

    @GetMapping("/workbench/member-workload")
    @Operation(summary = "获得成员工作量",
            description = "按负责人汇总未完成 / 全部施工任务，按项目经理汇总在建管理项目数；"
                    + "排序：未完成降序 → 总数降序 → userId 升序。无数据返回空列表")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<List<MemberWorkloadRespVO>> getMemberWorkload() {
        return success(workbenchService.getMemberWorkload());
    }

    @GetMapping("/workbench/member-workload/tasks")
    @Operation(summary = "获得某成员的任务明细",
            description = "该成员作为负责人的全部任务，未完成优先，再按项目、阶段、操作顺序；"
                    + "不在数据范围内的 userId 返回空列表")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<List<MemberTaskRespVO>> getMemberTasks(
            @RequestParam(value = "userId") Long userId) {
        return success(workbenchService.getMemberTasks(userId));
    }

    @GetMapping("/workbench/category-detail")
    @Operation(summary = "获得品类销售明细", description = "与工作台品类占比同口径：近 90 天创建的已签约方案明细，按品类名匹配，最多 100 行")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<List<WorkbenchCategoryDetailRespVO>> getCategoryDetail(
            @RequestParam(value = "name", required = false) String name) {
        return success(workbenchService.getCategoryDetail(name));
    }

    // ==================== 业务待办提醒 ====================

    @PostMapping("/reminder/scan")
    @Operation(summary = "手动触发今日待办提醒",
            description = "把「今天该干什么 + 已经拖过期的」汇成一条站内信发给当前登录人，顶栏铃铛即可看到。"
                    + "定时任务每天 8:00 也会自动跑一次；force=true 时忽略当日去重（用于验证）")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<Map<String, Object>> scanReminder(
            @RequestParam(value = "force", required = false, defaultValue = "false") Boolean force) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        return success(saasReminderService.scanAndSend(userId, Boolean.TRUE.equals(force)));
    }

    // ==================== 工作台卡片配置 ====================

    @GetMapping("/workbench/widget/list")
    @Operation(summary = "获得工作台卡片配置", description = "含已关闭的卡片，配置页要看到全部")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<List<WorkbenchWidgetRespVO>> getWidgetList() {
        return success(workbenchWidgetService.getWidgetList());
    }

    @PutMapping("/workbench/widget/save")
    @Operation(summary = "保存工作台卡片配置", description = "整体覆盖：提交的就是保存后生效的全部")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<Boolean> saveWidgets(@Valid @RequestBody WorkbenchWidgetSaveReqVO reqVO) {
        workbenchWidgetService.saveWidgets(reqVO);
        return success(true);
    }

    @GetMapping("/dashboard")
    @Operation(summary = "获得工作台 KPI",
            description = "一次返回老板最关心的 11 个数字 + 近 6 个月收支趋势。固定看本月，不接受日期参数")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<StatsDashboardRespVO> getDashboard() {
        return success(statsService.getDashboard());
    }

    @GetMapping("/customer")
    @Operation(summary = "获得客户统计",
            description = "按状态 / 渠道 / 业务员分组，含本月 vs 上月新增环比。startDate > endDate 时返回参数错误")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<StatsCustomerRespVO> getCustomerStats(@Valid StatsQueryReqVO reqVO) {
        return success(statsService.getCustomerStats(reqVO));
    }

    @GetMapping("/project")
    @Operation(summary = "获得项目统计",
            description = "按状态 / 门店分组，含本月 vs 上月签约金额环比。签约金额取关联方案的折后总额")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<StatsProjectRespVO> getProjectStats(@Valid StatsQueryReqVO reqVO) {
        return success(statsService.getProjectStats(reqVO));
    }

    @GetMapping("/purchase")
    @Operation(summary = "获得采购统计",
            description = "按状态分组的单数与金额、供应商 TOP 10、近 6 个月采购金额趋势（不含已取消）")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<StatsPurchaseRespVO> getPurchaseStats(@Valid StatsQueryReqVO reqVO) {
        return success(statsService.getPurchaseStats(reqVO));
    }

    @GetMapping("/stock")
    @Operation(summary = "获得库存统计",
            description = "按仓库分组、滞销预警（60 天无出库）、库存周转。按仓库的数据是时点快照，不随日期区间变化")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<StatsStockRespVO> getStockStats(@Valid StatsQueryReqVO reqVO) {
        return success(statsService.getStockStats(reqVO));
    }

    @GetMapping("/finance")
    @Operation(summary = "获得财务统计",
            description = "近 6 个月收支趋势 + 收支分类 TOP 10。只统计未冲正的凭证，按收付款时间归月")
    @PreAuthorize("@ss.hasPermission('saas:stats:query')")
    public CommonResult<StatsFinanceRespVO> getFinanceStats(@Valid StatsQueryReqVO reqVO) {
        return success(statsService.getFinanceStats(reqVO));
    }

}
