/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 点位设备控制结果
 *
 * 不抛异常而是返回 success=false + message：
 *   设备离线、HA 令牌过期这类失败是「业务上可预期」的，
 *   前端需要把原因显示给用户（「令牌失效」远比「系统异常」有用），
 *   抛异常会被全局处理器包成一句没信息量的话。
 */
@Schema(description = "管理后台 - 点位设备控制 Response VO")
@Data
public class PlanItemControlRespVO {

    @Schema(description = "是否成功")
    private Boolean success;

    @Schema(description = "失败原因（成功时为空）")
    private String message;

    @Schema(description = "控制后的视觉状态（前端据此立即刷新，不必再拉整张图）")
    private DeviceVisualVO visual;

}
