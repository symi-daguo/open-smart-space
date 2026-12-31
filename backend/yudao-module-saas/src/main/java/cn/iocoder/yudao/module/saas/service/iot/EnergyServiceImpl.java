/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.EnergyOverviewRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 用电安全：从已同步的设备 state 里提取能耗数据
 *
 * 为什么不做时序采集：
 * HA 同步时已经把 power/energy/voltage/current 的当前值落进 iot_device.state 了，
 * 直接聚合就能显示。建时序表要分区、定时任务、保留策略，对 4核4G 是实打实的负担，
 * 而用户要的是「能把数据提出来显示」。真要看趋势再单独加，不影响这里。
 *
 * 去重是个坑：同一个物理电表可能被多个 HA 实例各同步一份
 * （本机 2 个实例连同一个 HA，库里就有 2 条一样的）。
 * 直接 sum 会把电量算成两倍，所以按「实体前缀」归并成一块电表。
 */
@Slf4j
@Service
public class EnergyServiceImpl implements EnergyService {

    /** 电压正常区间：220V ±10%（198~242V）。超出判为异常，用来看线路/负载问题 */
    private static final BigDecimal V_MIN = new BigDecimal("198");
    private static final BigDecimal V_MAX = new BigDecimal("242");

    /**
     * 从实体名里抠出「电表标识」。
     * HA 的命名惯例是 sensor.<设备标识>_power / _energy / _voltage / _current，
     * 去掉域前缀和指标后缀，剩下的就是同一块表。
     */
    private static final Pattern METER_KEY = Pattern.compile(
            "^(?:sensor\\.)?(.+?)[._](power|energy|voltage|current)$", Pattern.CASE_INSENSITIVE);

    @Resource
    private DeviceMapper deviceMapper;

    @Override
    public EnergyOverviewRespVO getOverview(Long projectId) {
        List<DeviceDO> devices = deviceMapper.selectList(new LambdaQueryWrapperX<DeviceDO>()
                .in(DeviceDO::getDeviceClass, List.of("power", "energy", "voltage", "current"))
                .eqIfPresent(DeviceDO::getProjectId, projectId));

        // meterKey -> 累计中的电表
        Map<String, EnergyOverviewRespVO.Meter> merged = new LinkedHashMap<>();
        for (DeviceDO d : devices) {
            String key = resolveMeterKey(d.getEntityId());
            if (key == null) continue;
            EnergyOverviewRespVO.Meter m = merged.computeIfAbsent(key, k -> {
                EnergyOverviewRespVO.Meter x = new EnergyOverviewRespVO.Meter();
                x.setMeterKey(k);
                x.setName(cleanMeterName(d.getFriendlyName()));
                x.setProjectId(d.getProjectId());
                x.setRoomName(d.getRoomName());
                x.setAvailable(d.getAvailable());
                return x;
            });
            // 同一块表多条记录时，后面的覆盖前面的（视为更新）
            BigDecimal v = parseDecimal(d.getState());
            if (v == null) continue;
            switch (StrUtil.nullToEmpty(d.getDeviceClass())) {
                case "power" -> m.setPower(v);
                case "energy" -> m.setEnergy(v);
                case "voltage" -> m.setVoltage(v);
                case "current" -> m.setCurrent(v);
                default -> { }
            }
        }

        List<EnergyOverviewRespVO.Meter> meters = new ArrayList<>(merged.values());
        BigDecimal totalPower = BigDecimal.ZERO;
        BigDecimal totalEnergy = BigDecimal.ZERO;
        BigDecimal voltageSum = BigDecimal.ZERO;
        int voltageCnt = 0;
        int abnormal = 0;

        for (EnergyOverviewRespVO.Meter m : meters) {
            if (m.getPower() != null) totalPower = totalPower.add(m.getPower());
            if (m.getEnergy() != null) totalEnergy = totalEnergy.add(m.getEnergy());
            if (m.getVoltage() != null) {
                voltageSum = voltageSum.add(m.getVoltage());
                voltageCnt++;
                boolean bad = m.getVoltage().compareTo(V_MIN) < 0 || m.getVoltage().compareTo(V_MAX) > 0;
                m.setVoltageAbnormal(bad);
                if (bad) abnormal++;
            }
        }

        EnergyOverviewRespVO vo = new EnergyOverviewRespVO();
        vo.setMeterCount(meters.size());
        vo.setTotalPower(scale(totalPower, 2));
        vo.setTotalEnergy(scale(totalEnergy, 3));
        vo.setAvgVoltage(voltageCnt > 0
                ? voltageSum.divide(BigDecimal.valueOf(voltageCnt), 1, RoundingMode.HALF_UP)
                : null);
        vo.setAbnormalVoltageCount(abnormal);
        vo.setMeters(meters);
        return vo;
    }

    /** sensor.0214bcbef628_1_power -> 0214bcbef628_1；取不到返回 null（不是能耗实体） */
    static String resolveMeterKey(String entityId) {
        if (StrUtil.isBlank(entityId)) return null;
        Matcher mt = METER_KEY.matcher(entityId.trim());
        return mt.matches() ? mt.group(1) : null;
    }

    /** "0214BCBEF628_1 累计电能" -> "0214BCBEF628_1"，去掉指标后缀，作为电表显示名 */
    static String cleanMeterName(String friendlyName) {
        if (StrUtil.isBlank(friendlyName)) return null;
        String s = friendlyName.trim();
        s = s.replaceAll("\\s*(累计电能|功率|A相电压|A相电流|B相电压|B相电流|C相电压|C相电流)$", "");
        return s.trim();
    }

    private static BigDecimal parseDecimal(String raw) {
        if (StrUtil.isBlank(raw)) return null;
        String s = raw.trim();
        // HA 里不可用的实体会返回 "unavailable"/"unknown"，这些不是数字
        if (!s.matches("^-?\\d+(\\.\\d+)?$")) return null;
        try {
            return new BigDecimal(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static BigDecimal scale(BigDecimal v, int scale) {
        return v == null ? null : v.setScale(scale, RoundingMode.HALF_UP);
    }
}
