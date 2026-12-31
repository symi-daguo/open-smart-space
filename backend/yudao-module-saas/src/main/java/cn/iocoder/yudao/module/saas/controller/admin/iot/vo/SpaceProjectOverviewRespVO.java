/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 项目空间概览 Response VO
 *
 * 页面顶部的四张卡片 + 一条「还有 N 个房间没装 HA」的提示都用这一份数据，
 * 不做多次请求：空间数是空间表算的、实例数是实例表算的、设备数是设备表算的，
 * 三个数字必须来自同一时刻，否则卡片之间会互相矛盾。
 *
 * 设备数是「按实例归属」算的，不是按 iot_device.project_id 算的：
 * 设备是通过实例进来的，实例挂在哪个项目/空间，设备就属于哪里。
 * 早期手工填的 project_id 只在设备还没归属实例时才有意义，不能作为统计口径。
 */
@Schema(description = "管理后台 - 项目空间概览 Response VO")
@Data
public class SpaceProjectOverviewRespVO {

    @Schema(description = "项目编号", example = "2048")
    private Long projectId;

    @Schema(description = "空间总数", example = "12")
    private Integer spaceCount;

    @Schema(description = "城市数", example = "2")
    private Integer cityCount;

    @Schema(description = "楼栋数", example = "1")
    private Integer buildingCount;

    @Schema(description = "楼层数", example = "3")
    private Integer floorCount;

    @Schema(description = "房间数", example = "6")
    private Integer roomCount;

    @Schema(description = "其他类型空间数", example = "0")
    private Integer otherCount;

    @Schema(description = "项目下 HA 实例数（含项目级与空间级）", example = "3")
    private Integer instanceCount;

    @Schema(description = "在线实例数（status = 1）", example = "2")
    private Integer onlineInstanceCount;

    @Schema(description = "设备总数（按实例归属统计）", example = "128")
    private Integer deviceCount;

    @Schema(description = "在线设备数（available = true）", example = "120")
    private Integer onlineDeviceCount;

    @Schema(description = "没有任何实例覆盖的房间数", example = "2")
    private Integer uncoveredRoomCount;

    @Schema(description = "项目级实例数（space_id 为空，管全场）", example = "1")
    private Integer projectLevelInstanceCount;

}
