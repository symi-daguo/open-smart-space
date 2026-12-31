/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 施工模板 Response VO")
@Data
public class TemplateRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "模板名称")
    private String name;

    @Schema(description = "阶段配置 JSON")
    private String stages;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
