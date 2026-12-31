/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 测试通知结果 VO
 *
 * 单独建一个 VO 而不是直接回 AlertNotifier.NotifyResult：
 * 控制层不对内暴露 service 层的数据结构，以后通知渠道多了也是加这个 VO 的字段。
 */
@Schema(description = "管理后台 - 告警测试通知 Response VO")
@Data
public class AlertTestNotifyRespVO {

    @Schema(description = "是否发送成功")
    private Boolean success;

    @Schema(description = "状态：1 已发送 2 未配置 webhook 3 发送失败", example = "1")
    private Integer status;

    @Schema(description = "失败原因 / 未配置提示")
    private String message;

}
