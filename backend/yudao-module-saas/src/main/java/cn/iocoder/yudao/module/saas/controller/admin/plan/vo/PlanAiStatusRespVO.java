/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 方案 AI 生成对接状态 Response VO")
@Data
public class PlanAiStatusRespVO {

    @Schema(description = "是否已配置 A 侧 AI 服务（未配置时方案页不显示入口）", example = "false")
    private Boolean enabled;

    @Schema(description = "A 侧 Web 地址（用于跳转查看，未配置时为空）", example = "http://127.0.0.1:5173")
    private String webBaseUrl;
}
