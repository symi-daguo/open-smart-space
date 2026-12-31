/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 设备批量关联 Request VO
 *
 * 场景：一个项目装完 200 台设备，一台台挂房间太反人类。
 * 在列表里多选 + 选项目 + 填房间，一次挂完。
 */
@Schema(description = "管理后台 - 设备批量关联 Request VO")
@Data
public class DeviceBindReqVO {

    @Schema(description = "设备编号列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请先选择要关联的设备")
    private List<Long> deviceIds;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择要关联的项目")
    private Long projectId;

    @Schema(description = "方案里的房间名，如「主卧」；不填表示只挂项目不指定房间", example = "主卧")
    @Size(max = 64, message = "房间名不能超过 64 字")
    private String roomName;
}
