/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 项目状态流转 Request VO
 *
 * 单独成 VO 而不是复用 ProjectSaveReqVO：状态是状态机的一部分，
 * 不能和「改名称 / 地址」这样的普通字段混在同一个通用 update 里。
 */
@Schema(description = "管理后台 - 项目状态流转 Request VO")
@Data
public class ProjectStatusUpdateReqVO {

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "项目编号不能为空")
    private Long id;

    @Schema(description = "目标状态：1 待开工 2 施工中 3 已完成 4 已作废", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "目标状态不能为空")
    private Integer status;
}
