/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.scoring.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 评分场次 保存 Request VO")
@Data
public class ScoringSessionSaveReqVO {

    @Schema(description = "编号（修改时必填）")
    private Long id;

    @Schema(description = "活动编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "活动编号不能为空")
    private Long eventId;

    @Schema(description = "排课课次编号（可空：临时上场没有排课时不填）")
    private Long scheduleId;

    // 不能加 @NotNull：主流程允许只选排课课次、由 Service 从排课带出讲师。
    // 真正的非空校验在 ScoringServiceImpl.createSession 的 requireTeacher（带出之后）。
    @Schema(description = "讲师编号；留空时由排课带出", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Long teacherId;

    @Schema(description = "第几场，留空自动排到末尾")
    private Integer sessionNo;

    @Schema(description = "备注")
    private String remark;
}
