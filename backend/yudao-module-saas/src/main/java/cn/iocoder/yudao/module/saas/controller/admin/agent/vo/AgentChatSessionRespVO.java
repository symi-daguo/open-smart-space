package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 对话会话 Response VO")
@Data
public class AgentChatSessionRespVO {

    @Schema(description = "会话编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "来源：1=经营助手 2=知识问答", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer source;

    @Schema(description = "标题（首条提问前 40 字）")
    private String title;

    @Schema(description = "最后活跃时间")
    private LocalDateTime lastTime;

    @Schema(description = "消息条数（问 + 答）")
    private Integer msgCount;

    @Schema(description = "预览：最后一条助手回答前 60 字")
    private String preview;

}
