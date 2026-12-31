/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 施工模板新增 / 修改 Request VO
 *
 * stages 直接收 JSON 字符串（前端用文本框或 JSON 编辑器维护），
 * 服务端校验两件事：能否解析成数组、数组非空。
 */
@Schema(description = "管理后台 - 施工模板新增/修改 Request VO")
@Data
public class TemplateSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "标准智能家居施工流程")
    @NotEmpty(message = "模板名称不能为空")
    @Size(max = 64, message = "模板名称不能超过 64 字")
    private String name;

    @Schema(description = "阶段配置 JSON",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "[{\"name\":\"深化设计\",\"sort\":1,\"actions\":[\"派工\",\"开工\",\"完工\",\"验收\",\"签字\"]}]")
    @NotEmpty(message = "阶段配置不能为空")
    private String stages;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;
}
