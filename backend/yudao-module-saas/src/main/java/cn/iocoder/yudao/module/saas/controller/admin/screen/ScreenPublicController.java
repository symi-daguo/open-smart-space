/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.screen;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import jakarta.annotation.security.PermitAll;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.ServerNodeRateLimiterKeyResolver;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.EnergyOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.screen.vo.DeviceStatusRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.screen.ScreenShareTokenDO;
import cn.iocoder.yudao.module.saas.dal.mysql.screen.ScreenShareTokenMapper;
import cn.iocoder.yudao.module.saas.service.iot.DashboardService;
import cn.iocoder.yudao.module.saas.service.iot.EnergyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import lombok.Data;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.SCREEN_SHARE_TOKEN_INVALID;

/**
 * 大屏公开接口（免登录，供局域网电视直接打开）
 *
 * 为什么要单独开一个 Controller 而不是给现有接口加 @PermitAll：
 * 现有接口返回的是完整业务数据 —— 客户名单、合同金额、供应商、员工工单。
 * 把这些放开给「不登录也能访问」，等于把公司经营数据挂在墙上任人看。
 * 所以这里只做一件事：**挑出电视真正需要的那几个聚合数字**，其余一概不给。
 *
 * 租户识别不用请求头 tenant-id（那可以随便猜），而是用后台下发、不可枚举的
 * 分享 token：token → 记录里的 tenant_id → 进入租户上下文。换租户要换 token，
 * 猜 tenant-id 拿不到任何数据。
 *
 * 额外保护：
 *   - 限流按节点（所有电视加起来每分钟 60 次，够用且防止被当接口刷）
 *   - 生产部署时建议在 nginx 层限制只允许内网段访问 /saas/screen/public/
 */
@Tag(name = "大屏公开接口")
@PermitAll   // 免登录：局域网电视直接打开，但只给聚合数字 + 有效分享 token（见类注释）
@RestController
@RequestMapping("/saas/screen/public")
public class ScreenPublicController {

    @Resource
    private EnergyService energyService;

    @Resource
    private DashboardService dashboardService;

    @Resource
    private cn.iocoder.yudao.module.saas.dal.mysql.screen.ScreenWidgetConfigMapper widgetMapper;

    @Resource
    private cn.iocoder.yudao.module.saas.service.iot.DeviceStatusService deviceStatusService;

    @Resource
    private ScreenShareTokenMapper shareTokenMapper;

    /**
     * 大屏一次性取全部数据
     *
     * 为什么不拆成多个接口：电视端是「开着就不动」的场景，
     * 一个请求拿到全部数据比分 4 个请求更省事，也不会出现某块卡片刷了某块没刷。
     */
    @GetMapping("/overview")
    @Operation(summary = "获得大屏公开数据", description = "凭分享 token；只返回聚合数字，不含客户/金额/人员等明细")
    @Parameter(name = "token", description = "大屏分享 token", required = true)
    @Parameter(name = "projectId", description = "项目编号，空则全部门店汇总")
    @RateLimiter(time = 60, count = 60, keyResolver = ServerNodeRateLimiterKeyResolver.class,
            message = "大屏刷新过于频繁")
    public CommonResult<ScreenOverviewVO> getOverview(
            @RequestParam(value = "token", required = false) String token,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        return withTenant(token, () -> doBuildOverview(projectId));
    }

    private CommonResult<ScreenOverviewVO> doBuildOverview(Long projectId) {
        ScreenOverviewVO vo = new ScreenOverviewVO();

        // 设备侧：只有计数，没有设备清单
        // 用「不计授权」的版本：匿名请求没有登录用户，走 getOverview 会拿到空集 → 全是 0
        var dash = dashboardService.getOverviewWithoutGrant();
        if (dash != null && dash.getKpi() != null) {
            vo.setDeviceCount(dash.getKpi().getDeviceCount());
            vo.setDeviceOnline(dash.getKpi().getDeviceOnline());
            vo.setDeviceOnlineRate(dash.getKpi().getDeviceOnlineRate());
            vo.setInstanceCount(dash.getKpi().getInstanceCount());
            vo.setInstanceOnline(dash.getKpi().getInstanceOnline());
        }
        if (dash != null && dash.getDomainStats() != null) {
            List<DomainItem> ds = new ArrayList<>();
            dash.getDomainStats().forEach(d -> {
                DomainItem it = new DomainItem();
                it.setDomain(d.getDomain());
                it.setCount(d.getCount());
                it.setOnlineCount(d.getOnlineCount());
                ds.add(it);
            });
            vo.setDomainStats(ds);
        }

        // 用电侧：完整复用已有聚合逻辑（已做电表去重）
        EnergyOverviewRespVO energy = energyService.getOverview(projectId);
        if (energy != null) {
            vo.setMeterCount(energy.getMeterCount());
            vo.setTotalPower(energy.getTotalPower());
            vo.setTotalEnergy(energy.getTotalEnergy());
            vo.setAvgVoltage(energy.getAvgVoltage());
            vo.setAbnormalVoltageCount(energy.getAbnormalVoltageCount());
            // 只保留数值，去掉电表标识 / 名称 / 项目 / 房间：这些都是可定位到具体住户的线索
            vo.setMeters(stripMeterLocation(energy.getMeters()));
        }
        return success(vo);
    }

    /**
     * 电表明细只留读数，去掉能定位到具体房间的字段。
     * 大屏是公开接口，token 一旦外泄，meterKey + roomName 就等于把户型图送出去。
     */
    private static List<EnergyOverviewRespVO.Meter> stripMeterLocation(List<EnergyOverviewRespVO.Meter> meters) {
        if (meters == null) {
            return null;
        }
        meters.forEach(m -> {
            m.setMeterKey(null);
            m.setName(null);
            m.setProjectId(null);
            m.setRoomName(null);
        });
        return meters;
    }

    @GetMapping("/devices")
    @Operation(summary = "获得设备状态汇总", description = "凭分享 token；只返回按设备类型的数量汇总，不含设备名 / 房间 / 开启明细")
    @Parameter(name = "token", description = "大屏分享 token", required = true)
    @Parameter(name = "projectId", description = "项目编号，空则全部")
    @RateLimiter(time = 60, count = 60, keyResolver = ServerNodeRateLimiterKeyResolver.class,
            message = "刷新过于频繁")
    public CommonResult<DeviceStatusRespVO> getDevices(
            @RequestParam(value = "token", required = false) String token,
            @RequestParam(value = "projectId", required = false) Long projectId,
            @RequestParam(value = "domains", required = false) String domains) {
        return withTenant(token, () -> {
            List<String> list = StringUtils.hasText(domains)
                    ? java.util.Arrays.stream(domains.split(","))
                        .map(String::trim).filter(s -> !s.isEmpty()).toList()
                    : List.of();
            DeviceStatusRespVO vo = deviceStatusService.getStatus(projectId, list);
            aggregateByDomain(vo);
            return success(vo);
        });
    }

    /**
     * 公开大屏只要「每类设备几台在运行」，设备名 / 房间 / 开启时长都可能暴露住户作息。
     * 明细直接清空，只保留按域汇总的 groups。
     */
    private static void aggregateByDomain(DeviceStatusRespVO vo) {
        if (vo == null) {
            return;
        }
        vo.setActiveDevices(List.of());
        vo.setDetails(List.of());
    }

    @GetMapping("/widgets")
    @Operation(summary = "获得大屏要显示的组件", description = "凭分享 token；只有组件标识与名称，无业务数据")
    @Parameter(name = "token", description = "大屏分享 token", required = true)
    public CommonResult<List<WidgetItem>> getWidgets(
            @RequestParam(value = "token", required = false) String token) {
        return withTenant(token, () -> {
            List<WidgetItem> list = new ArrayList<>();
            for (cn.iocoder.yudao.module.saas.dal.dataobject.screen.ScreenWidgetConfigDO w
                    : widgetMapper.selectEnabledSorted()) {
                WidgetItem it = new WidgetItem();
                it.setKey(w.getWidgetKey());
                it.setType(w.getWidgetType());
                it.setLabel(w.getLabel());
                it.setConfigJson(w.getConfigJson());
                list.add(it);
            }
            return success(list);
        });
    }

    /**
     * 用分享 token 定位租户，并在请求期间设置租户上下文
     *
     * 免登录请求没有安全上下文，而 MyBatis 的租户拦截器会给每条 SQL 补 tenant_id。
     * 这里不信任请求头，只认 token 所属的租户；用完立刻清掉，避免线程复用串租户。
     */
    private <T> CommonResult<T> withTenant(String token, Supplier<CommonResult<T>> supplier) {
        Long tenantId = resolveTenantId(token);
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(tenantId);
        try {
            return supplier.get();
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }
    }

    private Long resolveTenantId(String token) {
        if (!StringUtils.hasText(token)) {
            throw exception(SCREEN_SHARE_TOKEN_INVALID);
        }
        ScreenShareTokenDO shareToken = shareTokenMapper.selectByToken(token.trim());
        if (shareToken == null || !Boolean.TRUE.equals(shareToken.getEnabled())
                || shareToken.getTenantId() == null) {
            throw exception(SCREEN_SHARE_TOKEN_INVALID);
        }
        return shareToken.getTenantId();
    }

    @Data
    public static class WidgetItem {
        private String key;
        private String type;
        private String label;
        /** 这张卡片的取数参数（JSON 字符串） */
        private String configJson;
    }

    @Data
    public static class ScreenOverviewVO {
        // 类型与 DashboardCommonVO.Kpi 保持一致（Long / Double），
        // 大屏只用来显示，不需要 BigDecimal 的高精度
        private Long deviceCount;
        private Long deviceOnline;
        private Double deviceOnlineRate;
        private Long instanceCount;
        private Long instanceOnline;
        private List<DomainItem> domainStats;

        private Integer meterCount;
        private BigDecimal totalPower;
        private BigDecimal totalEnergy;
        private BigDecimal avgVoltage;
        private Integer abnormalVoltageCount;
        private List<EnergyOverviewRespVO.Meter> meters;
    }

    @Data
    public static class DomainItem {
        private String domain;
        private Long count;
        private Long onlineCount;
    }
}
