/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 端到端自检结果（GET /saas/plan/agent/verify）
 *
 * <p>这是 Agent 交付后确认「真的成了」的唯一依据：每一项都必须真查库或真调服务，
 * 不能拿「apply 返回 200」当成功 —— 落库成功和客户打开链接能看到正确内容，是两件事。
 *
 * <p>{@code ok} = 没有任何 FAIL。WARN 表示能交付但值得看一眼。
 */
@Schema(description = "管理后台 - Agent 方案自检结果")
@Data
public class PlanAgentVerifyRespVO {

    public static final String PASS = "PASS";
    public static final String FAIL = "FAIL";
    public static final String WARN = "WARN";

    @Schema(description = "是否全部通过（没有任何 FAIL）")
    private Boolean ok;

    @Schema(description = "检查项明细")
    private java.util.List<PlanAgentCheckVO> checks = new java.util.ArrayList<>();

    @Schema(description = "统计：户型图/房间/墙/开口/点位/分享数据的实际数量")
    private Map<String, Object> stats = new LinkedHashMap<>();

    /** 单项检查 */
    @Schema(description = "单条自检项")
    @Data
    public static class PlanAgentCheckVO {

        @Schema(description = "检查项编码", example = "items.productValid")
        private String code;

        @Schema(description = "PASS / FAIL / WARN")
        private String status;

        @Schema(description = "人类可读说明")
        private String detail;

        @Schema(description = "实际值")
        private Object actual;

        @Schema(description = "期望值")
        private Object expected;

        public static PlanAgentCheckVO of(String code, String status, String detail, Object actual, Object expected) {
            PlanAgentCheckVO vo = new PlanAgentCheckVO();
            vo.setCode(code);
            vo.setStatus(status);
            vo.setDetail(detail);
            vo.setActual(actual);
            vo.setExpected(expected);
            return vo;
        }
    }
}
