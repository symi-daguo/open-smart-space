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

    @Data
    public static class Reference {
        private String title;
        private String content;
        private String knowledgeTitle;
        private Double score;
    }
}
