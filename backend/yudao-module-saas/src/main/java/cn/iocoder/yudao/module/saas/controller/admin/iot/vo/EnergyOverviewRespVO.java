/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 用电安全总览
 *
 * 数据直接来自 iot_device 的 state（HA 同步时已落库），不建时序表。
 * 取舍：只能看「当前」，看不了「趋势」。
 * 但用户明确说「没那么复杂，能把 HA 数据提出来显示就行」，
 * 而建时序表要分区、要采集任务、要保留策略，在 4核4G 上是负担。
 * 真要做趋势，后面单独加 iot_energy_sample，不影响这个接口。
 */
@Schema(description = "用电安全总览")
@Data
public class EnergyOverviewRespVO {

    @Schema(description = "电表数量（按实体去重后）")
    private Integer meterCount;

    @Schema(description = "当前总功率，单位 W")
    private BigDecimal totalPower;

    @Schema(description = "累计总电量，单位 kWh")
    private BigDecimal totalEnergy;

    @Schema(description = "平均电压，单位 V")
    private BigDecimal avgVoltage;

    @Schema(description = "电压异常数量（偏离 220V ±10% 的电表）")
    private Integer abnormalVoltageCount;

    @Schema(description = "电表明细")
    private List<Meter> meters;

    @Data
    public static class Meter {
        @Schema(description = "电表标识（实体前缀，如 0214BCBEF628_1）")
        private String meterKey;
        @Schema(description = "显示名")
        private String name;
        @Schema(description = "功率 W")
        private BigDecimal power;
        @Schema(description = "累计电量 kWh")
        private BigDecimal energy;
        @Schema(description = "电压 V")
        private BigDecimal voltage;
        @Schema(description = "电流 A")
        private BigDecimal current;
        @Schema(description = "所属项目")
        private Long projectId;
        @Schema(description = "所在房间/位置")
        private String roomName;
        @Schema(description = "是否在线")
        private Boolean available;
        @Schema(description = "电压是否异常")
        private Boolean voltageAbnormal;
    }
}
