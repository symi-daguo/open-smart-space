/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据看板 - 公共小对象
 *
 * 看板是「纯读聚合」模块，返回体里全是统计结果，没有实体 DO。
 * 这些小组件（KPI / 项目统计 / 空间统计 / 类型统计 / 告警项）在两个看板
 * （全局总览、单项目）里反复出现，集中放一个文件，避免为了几个字段
 * 建五六个只有 5 行的 VO 文件。
 *
 * Kpi 复用的说明：overview 和 project 两个场景要的指标不是同一组
 * （overview 有 projectCount / unboundDeviceCount，project 有 spaceWithoutInstance），
 * 但字段全是可空的 Long，共用一个类比拆两个类更好维护；用不到的那几个在 JSON 里是 null。
 * DashboardMapper 里的单行聚合也复用它，每次只填自己那几个字段。
 */
@Schema(description = "管理后台 - 数据看板公共对象")
public class DashboardCommonVO {

    /**
     * 指标卡数据
     */
    @Schema(description = "看板 KPI")
    @Data
    public static class Kpi {

        @Schema(description = "项目数", example = "8")
        private Long projectCount;

        @Schema(description = "空间数（城市/楼栋/楼层/房间合计）", example = "26")
        private Long spaceCount;

        @Schema(description = "没挂任何 HA 实例的空间数", example = "3")
        private Long spaceWithoutInstance;

        @Schema(description = "HA 实例总数", example = "3")
        private Long instanceCount;

        @Schema(description = "在线的 HA 实例数（status = 1）", example = "2")
        private Long instanceOnline;

        @Schema(description = "设备总数", example = "342")
        private Long deviceCount;

        @Schema(description = "在线设备数（available = true）", example = "87")
        private Long deviceOnline;

        @Schema(description = "设备在线率（百分比，保留 1 位小数）", example = "25.4")
        private Double deviceOnlineRate;

        @Schema(description = "未关联产品库的设备数（product_id 为空）", example = "342")
        private Long unboundDeviceCount;
    }

    /**
     * 一个项目的一行统计（全局总览的柱状图 + 明细表）
     */
    @Schema(description = "看板 - 项目统计")
    @Data
    public static class ProjectStat {

        @Schema(description = "项目编号", example = "1")
        private Long projectId;

        @Schema(description = "项目名称", example = "示例体验店")
        private String projectName;

        @Schema(description = "HA 实例数", example = "2")
        private Long instanceCount;

        @Schema(description = "在线实例数", example = "2")
        private Long instanceOnline;

        @Schema(description = "设备数", example = "180")
        private Long deviceCount;

        @Schema(description = "在线设备数", example = "60")
        private Long deviceOnline;

        @Schema(description = "空间数", example = "8")
        private Long spaceCount;
    }

    /**
     * 一个空间的一行统计（单项目看板的树形表）
     *
     * deviceCount / deviceOnline 是**含下级空间**的汇总值：
     * 楼栋行显示的是它下面所有楼层的设备合计，否则父节点全是 0 看着像没数据。
     */
    @Schema(description = "看板 - 空间统计")
    @Data
    public static class SpaceStat {

        @Schema(description = "空间编号", example = "10")
        private Long spaceId;

        @Schema(description = "空间名称", example = "客厅")
        private String spaceName;

        @Schema(description = "空间类型：1 城市 2 楼栋 3 楼层 4 房间 9 其他", example = "4")
        private Integer spaceType;

        @Schema(description = "层级，从 1 开始，前端按它缩进", example = "2")
        private Integer level;

        @Schema(description = "直接挂在这个空间上的 HA 实例数", example = "1")
        private Long instanceCount;

        @Schema(description = "设备数（含下级空间）", example = "24")
        private Long deviceCount;

        @Schema(description = "在线设备数（含下级空间）", example = "8")
        private Long deviceOnline;
    }

    /**
     * 一个设备域的统计
     */
    @Schema(description = "看板 - 设备类型统计")
    @Data
    public static class DomainStat {

        @Schema(description = "域（实体 ID 前缀）", example = "light")
        private String domain;

        @Schema(description = "该域设备数", example = "36")
        private Long count;

        @Schema(description = "该域在线设备数", example = "2")
        private Long onlineCount;
    }

    /**
     * 异常实例提醒项（status != 1 才会出现）
     */
    @Schema(description = "看板 - 实例异常提醒")
    @Data
    public static class InstanceWarning {

        @Schema(description = "实例编号", example = "1")
        private Long instanceId;

        @Schema(description = "实例名称", example = "智能空间平台 门店 HA")
        private String name;

        @Schema(description = "状态：0 未连接 1 在线 2 离线 3 异常", example = "2")
        private Integer status;

        @Schema(description = "最近一次失败原因", example = "无法连接到 http://127.0.0.1:8123（connect timed out）")
        private String lastError;

        @Schema(description = "最近一次心跳时间")
        private LocalDateTime lastHeartbeat;
    }

    /**
     * 离线设备提醒项（available = false 才会出现）
     */
    @Schema(description = "看板 - 离线设备提醒")
    @Data
    public static class DeviceWarning {

        @Schema(description = "设备编号", example = "1")
        private Long deviceId;

        @Schema(description = "HA 实体 ID", example = "light.ke_ting_zhu_deng")
        private String entityId;

        @Schema(description = "显示名", example = "客厅主灯")
        private String friendlyName;

        @Schema(description = "域", example = "light")
        private String domain;

        @Schema(description = "所属 HA 实例名", example = "智能空间平台 门店 HA")
        private String instanceName;

        @Schema(description = "状态快照", example = "unavailable")
        private String state;

        @Schema(description = "本地最后一次回源时间")
        private LocalDateTime lastSyncTime;
    }

}
