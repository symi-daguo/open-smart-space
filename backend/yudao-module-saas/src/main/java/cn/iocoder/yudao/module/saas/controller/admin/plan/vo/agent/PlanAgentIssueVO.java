/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 单条校验问题
 *
 * <p>{@code path} 必须是 JSON 路径式定位（{@code rooms[3].rectW}），Agent 拿到就能定位到
 * 文档里的具体某个字段，而不是只得到一句「房间不合法」。
 */
@Schema(description = "管理后台 - Agent 文档校验问题")
@Data
public class PlanAgentIssueVO {

    public static final String SEVERITY_ERROR = "ERROR";
    public static final String SEVERITY_WARN = "WARN";

    @Schema(description = "ERROR 阻断 apply；WARN 只提示", example = "ERROR")
    private String severity;

    @Schema(description = "机器可读的问题码", example = "ROOM_RECT_OUT_OF_BOUNDS")
    private String code;

    @Schema(description = "JSON 路径式定位", example = "rooms[3].rectW")
    private String path;

    @Schema(description = "人类可读说明")
    private String message;

    @Schema(description = "修复建议")
    private String hint;

    public static PlanAgentIssueVO error(String code, String path, String message, String hint) {
        return of(SEVERITY_ERROR, code, path, message, hint);
    }

    public static PlanAgentIssueVO warn(String code, String path, String message, String hint) {
        return of(SEVERITY_WARN, code, path, message, hint);
    }

    private static PlanAgentIssueVO of(String severity, String code, String path, String message, String hint) {
        PlanAgentIssueVO vo = new PlanAgentIssueVO();
        vo.setSeverity(severity);
        vo.setCode(code);
        vo.setPath(path);
        vo.setMessage(message);
        vo.setHint(hint);
        return vo;
    }
}
