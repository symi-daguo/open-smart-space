package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 对话日历项 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AgentChatCalendarItemVO {

    @Schema(description = "日期，格式 YYYY-MM-DD", example = "2026-11-04")
    private String date;

    @Schema(description = "当天的提问数", example = "3")
    private Integer count;

}
