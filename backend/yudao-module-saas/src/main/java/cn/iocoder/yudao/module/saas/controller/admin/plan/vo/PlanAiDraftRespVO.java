/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 方案 AI 生成（调 A）Response VO")
@Data
public class PlanAiDraftRespVO {

    @Schema(description = "B 侧方案编号", example = "1001")
    private Long planId;

    @Schema(description = "A 侧方案 id（不透明字符串，跨端不解析）", example = "2f0c1b7a-0000-4a00-9000-000000000001")
    private String aiExtPlanId;

    @Schema(description = "A 侧方案封面图链接（尽力读取，可为空）")
    private String aiCoverUrl;

    @Schema(description = "最近同步时间")
    private LocalDateTime aiSyncedAt;

    @Schema(description = "在 A 中查看方案的链接（未配置 AISERVICE_WEB_BASE_URL 时为空）")
    private String aiWebUrl;

    @Schema(description = "是否复用已同步的 A 方案（本次未重新调用 A）", example = "false")
    private Boolean reused;
}
