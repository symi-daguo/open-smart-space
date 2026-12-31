/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 设备 Response VO")
@Data
public class DeviceRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "HA 实例编号")
    private Long instanceId;

    @Schema(description = "HA 实例名（联表填充）", example = "门店一楼主机")
    private String instanceName;

    @Schema(description = "HA 实体 ID", example = "light.ke_ting_zhu_deng")
    private String entityId;

    @Schema(description = "显示名", example = "客厅主灯")
    private String friendlyName;

    @Schema(description = "域", example = "light")
    private String domain;

    @Schema(description = "设备类别", example = "temperature")
    private String deviceClass;

    @Schema(description = "HA 区域", example = "客厅")
    private String areaName;

    @Schema(description = "厂商")
    private String manufacturer;

    @Schema(description = "型号")
    private String model;

    @Schema(description = "关联产品编号")
    private Long productId;

    @Schema(description = "关联产品名（联表填充）", example = "筒灯 7.5W")
    private String productName;

    @Schema(description = "关联项目编号")
    private Long projectId;

    @Schema(description = "关联项目名（联表填充）", example = "大锅小区 3-1801 全屋智能")
    private String projectName;

    @Schema(description = "方案里的房间名", example = "主卧")
    private String roomName;

    @Schema(description = "状态快照（非实时，真实值以 HA 为准）", example = "on")
    private String state;

    @Schema(description = "HA attributes 原文 JSON")
    private String attributes;

    @Schema(description = "是否可用")
    private Boolean available;

    @Schema(description = "HA 的 last_changed")
    private LocalDateTime lastChanged;

    @Schema(description = "本地最后回源时间，用来判断这份快照有多旧")
    private LocalDateTime lastSynced;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
