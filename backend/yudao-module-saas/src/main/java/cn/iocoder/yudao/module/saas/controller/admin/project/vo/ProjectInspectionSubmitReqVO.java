/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 巡检提交 Request VO：录入巡检项 + 巡检人 + 时间
 *
 * 提交即判定结论：全部合格 → 2 已巡检；存在不合格项 → 3 有整改项，
 * 并按不合格项自动生成 biz_inspection_issue。判定放在服务端而不是让前端传状态，
 * 是因为「不合格却没有整改项」是最容易漏的一步（漏了这条整改就永远没人跟）。
 */
@Schema(description = "管理后台 - 巡检提交 Request VO")
@Data
public class ProjectInspectionSubmitReqVO {

    @Schema(description = "巡检单编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "巡检单编号不能为空")
    private Long id;

    @Schema(description = "巡检人编号（内部员工，可空）")
    private Long inspectorId;

    @Schema(description = "巡检人姓名（外部监理只填姓名）", example = "李工")
    private String inspectorName;

    @Schema(description = "巡检时间，不传取当前时间")
    private LocalDateTime inspectTime;

    @Schema(description = "结论说明（自由文本）")
    private String conclusion;

    @Schema(description = "巡检项", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "至少录入一个巡检项")
    @Valid
    private List<ProjectInspectionItemVO> items;

}
