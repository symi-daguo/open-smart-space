package cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * AI 用量分页查询 Request VO（GET /saas/ai/usage/page）。
 */
@Schema(description = "AI 用量分页查询 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AiUsageRecordPageReqVO extends PageParam {

    @Schema(description = "业务场景（精确匹配）")
    private String scene;
}
