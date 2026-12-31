/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardCommonVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardProjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardTrendRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DashboardMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DASHBOARD_PROJECT_REQUIRED;

/**
 * IoT 数据看板 Service 实现
 *
 * 实现上只做三件事，全部围绕「别把数据捞到内存里算」：
 *   1. 计数/求和全部下推给数据库（DashboardMapper 里的 @Select），
 *      Java 侧只接收「每个项目一行」「每个域一行」这种聚合结果；
 *   2. 多条分组结果的合并放在内存里做，但参与合并的行数上限是「项目数」，不是设备数；
 *   3. 百分比、趋势累计这类简单运算在 Java 里做，因为 SQL 里做四舍五入要写一堆 ROUND(..., 1)。
 *
 * 在线率口径（全模块统一，前端文案也对齐这个口径）：
 *   available = true 的设备数 / 设备总数 × 100，保留 1 位小数，四舍五入；
 *   总数 0 时返回 0.0，不返回 null，前端不用再判空。
 *   available 是「本地最后一次同步时 HA 里这个实体是不是 unavailable」，
 *   不是实时在线状态 —— 门店断电后要等下一次同步/刷新才会变红。
 */
@Service
@Validated
@Slf4j
public class DashboardServiceImpl implements DashboardService {

    /** 趋势最多看 90 天：再长就是月报的事，看板不背这个锅 */
    private static final int TREND_MAX_DAYS = 90;
    private static final int TREND_DEFAULT_DAYS = 7;

    @Resource
    private DashboardMapper dashboardMapper;

    /**
     * 只用来做「项目是否存在 + 当前租户可见」的校验，读一下 DO 就够了，
     * 没必要在 DashboardMapper 里再写一条 SELECT *。
     * selectById 自带逻辑删除与租户条件（@TableLogic + 租户拦截器）。
     */
    @Resource
    private ProjectMapper projectMapper;

    /**
     * 实例级授权：看板的每个聚合数都要落在「当前账号能看见的实例」范围内。
     * 不注入的话，被限制到单个门店的账号会看到全租户的规模，
     * 而且和他自己的设备列表对不上，看上去像系统算错了。
     */
    @Resource
    private InstanceGrantService instanceGrantService;

    // ==================== 一、全局总览 ====================

    @Override
    public DashboardOverviewRespVO getOverview() {
        // 看板的【设备/实例类】聚合（实例数、在线数、设备数、在线率、域分布、告警）
        // 全部落在实例授权范围内：被限制到 1 个门店的账号之前看到的是全租户几千台设备的 KPI，
        // 和他的设备列表完全对不上。
        // 【项目数 / 空间数】不挂实例（空间挂项目），仍是全租户口径 —— 这是有意的，不是漏过滤。
        Set<Long> visible = currentVisibleInstanceIds();
        return doGetOverview(visible);
    }

    @Override
    public DashboardOverviewRespVO getOverviewWithoutGrant() {
        // visible = null 表示不限制实例（Mapper 里配合 <if> 不做过滤）
        return doGetOverview(null);
    }

    private DashboardOverviewRespVO doGetOverview(Set<Long> visible) {
        if (visible != null && visible.isEmpty()) {
            // 空集直接返回全 0：空集合不能传给 SQL（IN () 非法），
            // 也不能靠 <if> 的「空则不过滤」——那反而会让没授权的账号看到全量
            return emptyOverview();
        }
        DashboardCommonVO.Kpi instanceKpi = dashboardMapper.selectOverviewInstanceKpi(visible);
        DashboardCommonVO.Kpi deviceKpi = dashboardMapper.selectOverviewDeviceKpi(visible);

        DashboardCommonVO.Kpi kpi = new DashboardCommonVO.Kpi();
        // 项目 / 空间不挂实例，故不按实例授权过滤（全租户口径）
        kpi.setProjectCount(nvl(dashboardMapper.selectProjectCount()));
        kpi.setSpaceCount(nvl(dashboardMapper.selectSpaceCount()));
        kpi.setInstanceCount(nvl(instanceKpi.getInstanceCount()));
        kpi.setInstanceOnline(nvl(instanceKpi.getInstanceOnline()));
        kpi.setDeviceCount(nvl(deviceKpi.getDeviceCount()));
        kpi.setDeviceOnline(nvl(deviceKpi.getDeviceOnline()));
        kpi.setUnboundDeviceCount(nvl(deviceKpi.getUnboundDeviceCount()));
        kpi.setDeviceOnlineRate(rate(kpi.getDeviceOnline(), kpi.getDeviceCount()));

        DashboardOverviewRespVO respVO = new DashboardOverviewRespVO();
        respVO.setKpi(kpi);
        respVO.setProjectStats(buildProjectStats(visible));
        respVO.setDomainStats(dashboardMapper.selectOverviewDomainStatList(visible));
        respVO.setInstanceWarnings(dashboardMapper.selectInstanceWarningList(visible));
        return respVO;
    }

    /** 当前账号可见的实例；null = 不限制（超管 / 未配授权），空集 = 一个都看不到 */
    private Set<Long> currentVisibleInstanceIds() {
        return instanceGrantService.getAccessibleInstanceIds(SecurityFrameworkUtils.getLoginUserId());
    }

    /** 空集时的看板结构：数字全 0、列表全空，结构完整（前端不用改判空逻辑） */
    private static DashboardOverviewRespVO emptyOverview() {
        DashboardCommonVO.Kpi kpi = new DashboardCommonVO.Kpi();
        kpi.setProjectCount(0L);
        kpi.setSpaceCount(0L);
        kpi.setInstanceCount(0L);
        kpi.setInstanceOnline(0L);
        kpi.setDeviceCount(0L);
        kpi.setDeviceOnline(0L);
        kpi.setUnboundDeviceCount(0L);
        kpi.setDeviceOnlineRate(0.0);

        DashboardOverviewRespVO respVO = new DashboardOverviewRespVO();
        respVO.setKpi(kpi);
        respVO.setProjectStats(Collections.emptyList());
        respVO.setDomainStats(Collections.emptyList());
        respVO.setInstanceWarnings(Collections.emptyList());
        return respVO;
    }

    /**
     * 合并三条「按项目分组」的统计
     *
     * 骨架用项目表（保证 0 设备的项目也出现 —— 新签还没进场的项目如果直接消失，
     * 老板会以为项目丢了），再按 projectId 把实例/设备/空间的数字填进去。
     */
    private List<DashboardCommonVO.ProjectStat> buildProjectStats(Set<Long> instanceIds) {
        Map<Long, DashboardCommonVO.ProjectStat> stats = new LinkedHashMap<>();
        for (DashboardCommonVO.ProjectStat row : dashboardMapper.selectProjectList()) {
            DashboardCommonVO.ProjectStat stat = new DashboardCommonVO.ProjectStat();
            stat.setProjectId(row.getProjectId());
            stat.setProjectName(row.getProjectName());
            stat.setInstanceCount(0L);
            stat.setInstanceOnline(0L);
            stat.setDeviceCount(0L);
            stat.setDeviceOnline(0L);
            stat.setSpaceCount(0L);
            stats.put(stat.getProjectId(), stat);
        }
        for (DashboardCommonVO.ProjectStat row : dashboardMapper.selectProjectInstanceStatList(instanceIds)) {
            DashboardCommonVO.ProjectStat stat = stats.get(row.getProjectId());
            if (stat == null) {
                // 实例挂在已被删除的项目下（脏数据）：不进榜，避免出现没有名字的空行
                continue;
            }
            stat.setInstanceCount(nvl(row.getInstanceCount()));
            stat.setInstanceOnline(nvl(row.getInstanceOnline()));
        }
        for (DashboardCommonVO.ProjectStat row : dashboardMapper.selectProjectDeviceStatList(instanceIds)) {
            DashboardCommonVO.ProjectStat stat = stats.get(row.getProjectId());
            if (stat == null) {
                continue;
            }
            stat.setDeviceCount(nvl(row.getDeviceCount()));
            stat.setDeviceOnline(nvl(row.getDeviceOnline()));
        }
        for (DashboardCommonVO.ProjectStat row : dashboardMapper.selectProjectSpaceCountGroupByProject()) {
            DashboardCommonVO.ProjectStat stat = stats.get(row.getProjectId());
            if (stat == null) {
                continue;
            }
            stat.setSpaceCount(nvl(row.getSpaceCount()));
        }

        List<DashboardCommonVO.ProjectStat> list = new ArrayList<>(stats.values());
        // 设备数倒序，同数量时按 id 升序，保证每次刷新顺序一致（柱状图不要跳来跳去）
        list.sort(Comparator.comparing(DashboardCommonVO.ProjectStat::getDeviceCount,
                        Comparator.reverseOrder())
                .thenComparing(DashboardCommonVO.ProjectStat::getProjectId));
        return list;
    }

    // ==================== 二、单项目看板 ====================

    @Override
    public DashboardProjectRespVO getProjectDashboard(Long projectId) {
        if (projectId == null) {
            throw exception(DASHBOARD_PROJECT_REQUIRED);
        }
        ProjectDO project = projectMapper.selectById(projectId);
        if (project == null) {
            // 不存在或不属于当前租户：返回空结构，前端渲染空状态（详见 DashboardProjectRespVO 注释）
            log.debug("[getProjectDashboard][项目({}) 不存在或不可见，返回空看板]", projectId);
            return emptyProjectDashboard();
        }
        // 授权：单项目看板也必须落在实例范围内。
        // 之前这里只按 projectId 过滤，「被授权实例 A（属项目 P1）」的账号
        // 直接请求 projectId=P2 就能拿到 P2 的设备数、在线率、域分布、离线告警。
        // 注意这个判断和上面的「项目不存在」是两回事：项目可见 ≠ 项目里的实例对你可见。
        Set<Long> visible = currentVisibleInstanceIds();
        if (visible != null && visible.isEmpty()) {
            return emptyProjectDashboard();
        }

        DashboardCommonVO.Kpi instanceKpi = dashboardMapper.selectProjectInstanceKpi(projectId, visible);
        DashboardCommonVO.Kpi deviceKpi = dashboardMapper.selectProjectDeviceKpi(projectId, visible);

        DashboardCommonVO.Kpi kpi = new DashboardCommonVO.Kpi();
        kpi.setSpaceCount(nvl(dashboardMapper.selectProjectSpaceCount(projectId)));
        kpi.setSpaceWithoutInstance(nvl(dashboardMapper.selectProjectSpaceWithoutInstance(projectId)));
        kpi.setInstanceCount(nvl(instanceKpi.getInstanceCount()));
        kpi.setInstanceOnline(nvl(instanceKpi.getInstanceOnline()));
        kpi.setDeviceCount(nvl(deviceKpi.getDeviceCount()));
        kpi.setDeviceOnline(nvl(deviceKpi.getDeviceOnline()));
        kpi.setUnboundDeviceCount(nvl(deviceKpi.getUnboundDeviceCount()));
        kpi.setDeviceOnlineRate(rate(kpi.getDeviceOnline(), kpi.getDeviceCount()));

        DashboardProjectRespVO respVO = new DashboardProjectRespVO();
        respVO.setProject(buildProjectBrief(project));
        respVO.setKpi(kpi);
        respVO.setSpaceStats(dashboardMapper.selectSpaceStatList(projectId, visible));
        respVO.setDomainStats(dashboardMapper.selectProjectDomainStatList(projectId, visible));
        respVO.setDeviceWarnings(dashboardMapper.selectProjectDeviceWarningList(projectId, visible));
        return respVO;
    }

    private static DashboardProjectRespVO.ProjectBrief buildProjectBrief(ProjectDO project) {
        DashboardProjectRespVO.ProjectBrief brief = new DashboardProjectRespVO.ProjectBrief();
        brief.setId(project.getId());
        brief.setName(project.getName());
        brief.setProjectNo(project.getProjectNo());
        brief.setAddress(project.getAddress());
        brief.setStatus(project.getStatus());
        return brief;
    }

    private static DashboardProjectRespVO emptyProjectDashboard() {
        DashboardCommonVO.Kpi kpi = new DashboardCommonVO.Kpi();
        kpi.setSpaceCount(0L);
        kpi.setSpaceWithoutInstance(0L);
        kpi.setInstanceCount(0L);
        kpi.setInstanceOnline(0L);
        kpi.setDeviceCount(0L);
        kpi.setDeviceOnline(0L);
        kpi.setDeviceOnlineRate(0.0);
        kpi.setUnboundDeviceCount(0L);

        DashboardProjectRespVO respVO = new DashboardProjectRespVO();
        respVO.setProject(null);
        respVO.setKpi(kpi);
        respVO.setSpaceStats(Collections.emptyList());
        respVO.setDomainStats(Collections.emptyList());
        respVO.setDeviceWarnings(Collections.emptyList());
        return respVO;
    }

    // ==================== 三、趋势 ====================

    @Override
    public DashboardTrendRespVO getTrend(Integer days) {
        int span = clampDays(days);
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(span - 1L);
        LocalDateTime startTime = startDate.atStartOfDay();

        // 趋势同样是「本租户的设备规模」，必须按实例授权过滤
        Set<Long> visible = currentVisibleInstanceIds();
        if (visible != null && visible.isEmpty()) {
            DashboardTrendRespVO empty = new DashboardTrendRespVO();
            empty.setDays(span);
            List<DashboardTrendRespVO.TrendPoint> points = new ArrayList<>(span);
            for (LocalDate day = startDate; !day.isAfter(today); day = day.plusDays(1)) {
                DashboardTrendRespVO.TrendPoint point = new DashboardTrendRespVO.TrendPoint();
                point.setStatDate(day);
                point.setNewDeviceCount(0L);
                point.setTotalDeviceCount(0L);
                points.add(point);
            }
            empty.setPoints(points);
            empty.setCurrentDeviceCount(0L);
            empty.setCurrentOnlineDeviceCount(0L);
            empty.setCurrentOnlineRate(0.0);
            empty.setNote("当前账号没有可见的 HA 实例，趋势数据为空。");
            return empty;
        }

        // 窗口之前就存在的存量：趋势图第一天的总量 = 存量 + 当天新增，否则曲线会从 0 起跳
        long base = nvl(dashboardMapper.selectDeviceCountBefore(startTime, visible));
        Map<LocalDate, Long> newCountByDay = new HashMap<>();
        for (DashboardTrendRespVO.DailyNewDevice row : dashboardMapper.selectDailyNewDeviceList(startTime, visible)) {
            newCountByDay.put(row.getStatDate(), nvl(row.getNewCount()));
        }

        List<DashboardTrendRespVO.TrendPoint> points = new ArrayList<>(span);
        long running = base;
        for (LocalDate day = startDate; !day.isAfter(today); day = day.plusDays(1)) {
            long newCount = newCountByDay.getOrDefault(day, 0L);
            running += newCount;
            DashboardTrendRespVO.TrendPoint point = new DashboardTrendRespVO.TrendPoint();
            point.setStatDate(day);
            point.setNewDeviceCount(newCount);
            point.setTotalDeviceCount(running);
            points.add(point);
        }

        DashboardCommonVO.Kpi deviceKpi = dashboardMapper.selectOverviewDeviceKpi(visible);
        long currentCount = nvl(deviceKpi.getDeviceCount());
        long currentOnline = nvl(deviceKpi.getDeviceOnline());

        DashboardTrendRespVO respVO = new DashboardTrendRespVO();
        respVO.setDays(span);
        respVO.setPoints(points);
        respVO.setCurrentDeviceCount(currentCount);
        respVO.setCurrentOnlineDeviceCount(currentOnline);
        respVO.setCurrentOnlineRate(rate(currentOnline, currentCount));
        respVO.setNote("设备新增按 iot_device.create_time（首次同步入库时间）统计，不是 HA 侧的安装时间；"
                + "历史在线率需要每天定时快照，本模块暂未采集，因此只提供当前在线率，不画历史曲线。");
        return respVO;
    }

    private static int clampDays(Integer days) {
        if (days == null) {
            return TREND_DEFAULT_DAYS;
        }
        return Math.min(Math.max(days, 1), TREND_MAX_DAYS);
    }

    // ==================== 工具 ====================

    /**
     * 百分比，保留 1 位小数；分母为 0 时给 0.0（前端不用再判 null）
     */
    private static Double rate(long part, long total) {
        if (total <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(part * 100.0 / total)
                .setScale(1, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static long nvl(Long value) {
        return value == null ? 0L : value;
    }

}
