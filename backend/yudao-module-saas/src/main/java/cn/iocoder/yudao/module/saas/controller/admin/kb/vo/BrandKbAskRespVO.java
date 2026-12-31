/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 知识库提问 Response VO")
@Data
public class BrandKbAskRespVO {

    @Schema(description = "回答内容")
    private String answer;

    @Schema(description = "引用来源")
    private List<Reference> references;

    @Schema(description = "耗时毫秒")
    private Long costMs;

    @Schema(description = "对话日志的会话编号；前端下次提问带上它即可续在同一会话")
    private Long sessionId;

    /** 实际检索模式：vector=向量语义检索，keyword=关键词词级匹配 */
    @Schema(description = "检索模式：vector / keyword")
    private String retrievalMode;

    /** 检索模式的中文展示名，如「向量检索」「关键词检索」 */
    @Schema(description = "检索模式中文文案，直接展示")
    private String retrievalModeLabel;

    @Data
    public static class Reference {
        private String title;
        private String content;
        private String knowledgeTitle;
        private Double score;
    }
}
