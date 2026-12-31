/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.screen.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 设备状态汇总（大屏用）
 *
 * 只给「开着几台 / 共几台」和正在运行的设备名，不给设备 id、不给实体 id。
 * 电视挂在墙上，路过的人能看到的大致就是这些；再多的信息没必要暴露。
 */
@Schema(description = "设备状态汇总")
@Data
public class DeviceStatusRespVO {

    @Schema(description = "各类设备统计")
    private List<Group> groups;

    @Schema(description = "正在运行的设备（灯/开关/空调等），最多 20 条")
    private List<Active> activeDevices;

    @Schema(description = "按类型分组的明细：一眼看清「哪几盏灯开着」")
    private List<DomainDetail> details;

    @Data
    public static class Group {
        @Schema(description = "域，如 light")
        private String domain;
        @Schema(description = "中文名，如 灯光")
        private String label;
        @Schema(description = "总数")
        private Long total;
        @Schema(description = "开启/运行中的数量")
        private Long active;
    }

    @Data
    public static class Active {
        @Schema(description = "显示名")
        private String name;
        @Schema(description = "域，如 light")
        private String domain;
        @Schema(description = "域的中文名")
        private String label;
        @Schema(description = "房间/位置，没填就是空")
        private String room;
        @Schema(description = "在线")
        private Boolean available;
        @Schema(description = "开启时间", example = "yyyy-MM-dd HH:mm")
        private String onSince;
        @Schema(description = "已开启多久，人话", example = "29 小时")
        private String onDuration;
    }

    @Data
    public static class DomainDetail {
        @Schema(description = "域，如 light")
        private String domain;
        @Schema(description = "中文名，如 灯光")
        private String label;
        @Schema(description = "总数")
        private Long total;
        @Schema(description = "开启数")
        private Long active;
        @Schema(description = "这一类的开启设备明细")
        private List<Active> devices;
    }
}
