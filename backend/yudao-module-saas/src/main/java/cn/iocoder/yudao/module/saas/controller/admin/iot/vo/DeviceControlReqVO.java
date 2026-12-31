/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 设备控制 Request VO")
@Data
public class DeviceControlReqVO {

    @Schema(description = "设备编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "设备编号不能为空")
    private Long deviceId;

    /**
     * 调用的 HA 服务名，例如 turn_on / turn_off / toggle / set_cover_position
     *
     * 只允许白名单内的服务（见 DeviceServiceImpl 的 ALLOWED_SERVICES）。
     * 不做成「任意服务名透传」是故意的：HA 的服务空间很大，
     * 透传等于把整个 HA 的自动化能力暴露给前端，一个拼错的服务名可能触发意外的自动化。
     */
    @Schema(description = "HA 服务名", requiredMode = Schema.RequiredMode.REQUIRED, example = "turn_on")
    @NotEmpty(message = "服务不能为空")
    private String service;

    @Schema(description = "服务参数，例如 {\"brightness\": 200}")
    private Map<String, Object> data;
}
