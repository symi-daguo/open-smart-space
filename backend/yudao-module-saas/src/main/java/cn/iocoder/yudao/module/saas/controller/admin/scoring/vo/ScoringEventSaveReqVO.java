/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.scoring.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

@Schema(description = "管理后台 - 评分活动 保存 Request VO")
@Data
public class ScoringEventSaveReqVO {

    @Schema(description = "编号（修改时必填）")
    private Long id;

    @Schema(description = "活动名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026 秋季讲师评比")
    @NotEmpty(message = "活动名称不能为空")
    private String name;

    @Schema(description = "活动说明")
    private String description;

    @Schema(description = "每场打分窗口秒数，默认 120（原文固定 2 分钟）", example = "120")
    private Integer scoreSeconds;

    @Schema(description = "备注")
    private String remark;
}
