/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 设备控制 Response VO")
@Data
public class DeviceControlRespVO {

    @Schema(description = "是否成功", example = "true")
    private Boolean success;

    @Schema(description = "执行后的实体状态（回读 HA 得到，拿不到则为 null）", example = "on")
    private String state;

    @Schema(description = "失败原因（成功时为 null）")
    private String message;

    @Schema(description = "HA 返回的 HTTP 状态码（成功 200，失败时用于区分令牌/实体/参数问题）", example = "200")
    private Integer httpStatus;
}
