/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.screen.vo.DeviceStatusRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 设备状态汇总
 *
 * 「开着」的判定按域不同，不能一律用 state == "on"：
 *   light / switch / fan / input_boolean  → on
 *   climate                              → 不是 off 就算在运行（cool/heat/auto…）
 *   cover                                → open / opening
 *   media_player                         → playing / paused
 *   lock                                 → unlocked 才算「开着」（锁着是常态，不列）
 * 状态值来自 HA 原始 state，不翻译（翻译在展示层做，避免这里硬编码文案）。
 */
@Slf4j
@Service
public class DeviceStatusServiceImpl implements DeviceStatusService {

    /** 域 → 中文名。没列到的域用原名，不硬编一个假中文。 */
    private static final Map<String, String> DOMAIN_LABEL = Map.ofEntries(
            Map.entry("light", "灯光"),
            Map.entry("switch", "开关"),
            Map.entry("fan", "风扇"),
            Map.entry("climate", "空调"),
            Map.entry("cover", "窗帘"),
            Map.entry("media_player", "影音"),
            Map.entry("lock", "门锁"),
            Map.entry("vacuum", "扫地机"),
            Map.entry("camera", "摄像头"),
            Map.entry("sensor", "传感器"),
            Map.entry("binary_sensor", "感应器")
    );

    /** 需要在大屏上汇总的域 */
    private static final List<String> TRACKED = List.of(
            "light", "switch", "fan", "climate", "cover", "media_player", "lock");

    /** 判定「开着」的状态集合，按域 */
    private static final Map<String, Set<String>> ACTIVE_STATES = Map.of(
            "light", Set.of("on"),
            "switch", Set.of("on"),
            "fan", Set.of("on"),
            "cover", Set.of("open", "opening"),
            "media_player", Set.of("playing", "paused"),
            "lock", Set.of("unlocked")
    );

    @Resource
    private DeviceMapper deviceMapper;

    @Override
    public DeviceStatusRespVO getStatus(Long projectId, List<String> domains) {
        // 后台可限定只看某几类（比如只关心灯光），传空就是全部
        List<String> tracked = (domains == null || domains.isEmpty())
                ? TRACKED
                : TRACKED.stream().filter(domains::contains).toList();
        if (tracked.isEmpty()) {
            // 配了一个都不认识的值：返回空而不是全量，避免「以为筛了其实没筛」
            DeviceStatusRespVO empty = new DeviceStatusRespVO();
            empty.setGroups(List.of());
            empty.setActiveDevices(List.of());
            empty.setDetails(List.of());
            return empty;
        }
        List<DeviceDO> devices = deviceMapper.selectList(new LambdaQueryWrapperX<DeviceDO>()
                .in(DeviceDO::getDomain, tracked)
                .eqIfPresent(DeviceDO::getProjectId, projectId));

        // domain -> [total, active]
        Map<String, long[]> stat = new LinkedHashMap<>();
        for (String d : tracked) stat.put(d, new long[]{0, 0});

        List<DeviceStatusRespVO.Active> actives = new ArrayList<>();
        for (DeviceDO d : devices) {
            String domain = StrUtil.nullToEmpty(d.getDomain());
            long[] cell = stat.get(domain);
            if (cell == null) continue;
            cell[0]++;
            if (!isActive(domain, d.getState())) continue;
            cell[1]++;
            actives.add(toActive(d, domain));
        }

        // 按类型分组：大屏上「哪几盏灯开着」比一串平铺的设备名好读
        Map<String, List<DeviceStatusRespVO.Active>> byDomain = new LinkedHashMap<>();
        for (DeviceStatusRespVO.Active a : actives) {
            byDomain.computeIfAbsent(a.getDomain(), k -> new ArrayList<>()).add(a);
        }

        List<DeviceStatusRespVO.Group> groups = new ArrayList<>();
        for (String d : tracked) {
            long[] cell = stat.get(d);
            if (cell[0] == 0) continue;      // 没有这类设备就不显示，避免一排 0
            DeviceStatusRespVO.Group g = new DeviceStatusRespVO.Group();
            g.setDomain(d);
            g.setLabel(DOMAIN_LABEL.getOrDefault(d, d));
            g.setTotal(cell[0]);
            g.setActive(cell[1]);
            groups.add(g);
        }

        List<DeviceStatusRespVO.DomainDetail> details = new ArrayList<>();
        for (DeviceStatusRespVO.Group g : groups) {
            List<DeviceStatusRespVO.Active> list = byDomain.get(g.getDomain());
            if (list == null || list.isEmpty()) continue;
            DeviceStatusRespVO.DomainDetail d = new DeviceStatusRespVO.DomainDetail();
            d.setDomain(g.getDomain());
            d.setLabel(g.getLabel());
            d.setTotal(g.getTotal());
            d.setActive(g.getActive());
            d.setDevices(list);
            details.add(d);
        }

        // 扁平列表只给前 20 条：电视一屏放不下更多，传多了也是浪费
        if (actives.size() > 20) actives = actives.subList(0, 20);

        DeviceStatusRespVO vo = new DeviceStatusRespVO();
        vo.setGroups(groups);
        vo.setActiveDevices(actives);
        vo.setDetails(details);
        return vo;
    }

    private boolean isActive(String domain, String state) {
        if (StrUtil.isBlank(state)) return false;
        Set<String> set = ACTIVE_STATES.get(domain);
        if (set == null) {
            // climate 这类没有固定「开」值，排除掉明确的关闭态
            return !Set.of("off", "unavailable", "unknown", "idle").contains(state.toLowerCase());
        }
        return set.contains(state.toLowerCase());
    }

    private DeviceStatusRespVO.Active toActive(DeviceDO d, String domain) {
        DeviceStatusRespVO.Active a = new DeviceStatusRespVO.Active();
        // 名字优先用 friendly_name；没有就退化到实体 id（至少能认出来是哪台）
        a.setName(StrUtil.blankToDefault(d.getFriendlyName(), d.getEntityId()));
        a.setDomain(domain);
        a.setLabel(DOMAIN_LABEL.getOrDefault(domain, domain));
        // 位置优先级：方案里手工绑的房间 > HA 的 area
        // 两级都空就返回 null 让前端整列不渲染 —— 一行一个「未分配位置」重复 20 遍，
        // 在电视上比没有更吵，也没传达任何信息。
        a.setRoom(StrUtil.isNotBlank(d.getRoomName()) ? d.getRoomName()
                : (StrUtil.isBlank(d.getAreaName()) ? null : d.getAreaName()));
        a.setAvailable(d.getAvailable());

        java.time.LocalDateTime since = d.getLastChanged();
        if (since != null) {
            a.setOnSince(since.format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")));
            a.setOnDuration(humanDuration(java.time.Duration.between(since, java.time.LocalDateTime.now())));
        }
        return a;
    }

    /**
     * 时长说人话：电视上没人想看 "1天5小时12分7秒"，"1 天 5 小时" 就够。
     * 超过 24 小时不再往下细到分钟 —— 精度没意义，字数还占地方。
     */
    static String humanDuration(java.time.Duration dur) {
        if (dur == null || dur.isNegative()) return "";
        long mins = dur.toMinutes();
        if (mins < 1) return "刚开启";
        if (mins < 60) return mins + " 分钟";
        long hours = dur.toHours();
        if (hours < 24) {
            long m = mins % 60;
            return m > 0 ? hours + " 小时 " + m + " 分" : hours + " 小时";
        }
        long days = dur.toDays();
        long h = hours % 24;
        return h > 0 ? days + " 天 " + h + " 小时" : days + " 天";
    }
}
