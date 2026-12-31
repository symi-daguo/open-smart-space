/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 巡检单创建 / 修改 Request VO
 *
 * 创建时只定「哪个项目、什么类型的巡检」，巡检项在提交（submit）时才填：
 * 走到现场打开手机才发现「哪几项要检查」，提前填等于抄模板。
 */
@Schema(description = "管理后台 - 项目巡检单创建/修改 Request VO")
@Data
public class ProjectInspectionSaveReqVO {

    @Schema(description = "巡检单编号，修改时必填")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择项目")
    private Long projectId;

    @Schema(description = "巡检类型：1 定期 2 专项 3 整改复检", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择巡检类型")
    @Min(value = 1, message = "巡检类型只能是 1 定期 / 2 专项 / 3 整改复检")
    @Max(value = 3, message = "巡检类型只能是 1 定期 / 2 专项 / 3 整改复检")
    private Integer type;

    @Schema(description = "备注")
    private String remark;

}
