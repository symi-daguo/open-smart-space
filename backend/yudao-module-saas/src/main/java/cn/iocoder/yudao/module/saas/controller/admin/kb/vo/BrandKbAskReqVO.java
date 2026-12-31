/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 知识库提问 Request VO")
@Data
public class BrandKbAskReqVO {

    @Schema(description = "配置编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long configId;

    @Schema(description = "问题", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "问题不能为空")
    @Size(max = 2000, message = "问题不能超过 2000 字")
    private String query;

    @Schema(description = "对话日志的会话编号；首次提问不传，后端创建后随结果回传，后续提问带上以续在同一会话")
    private Long sessionId;
}
