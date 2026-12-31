/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 客户问答归档新增 Request VO")
@Data
public class QaArchiveSaveReqVO {

    @Schema(description = "客户编号；与 projectId 至少填一个")
    private Long customerId;

    @Schema(description = "项目编号；与 customerId 至少填一个")
    private Long projectId;

    @Schema(description = "关联接待编号（可选）")
    private Long receptionId;

    @Schema(description = "来源：chat / mcp / manual，默认 manual；接口会按调用通道纠正")
    @Size(max = 16)
    private String source;

    @Size(max = 2000, message = "问题不能超过 2000 个字符")
    private String question;

    @Size(max = 20000, message = "答案不能超过 20000 个字符")
    private String answer;

    @Schema(description = "引用来源 JSON 原文（可选）")
    @Size(max = 10000)
    private String refs;
}