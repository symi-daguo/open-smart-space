/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 套用模板 Request VO
 *
 * 套用 = 用模板的房间 + 产品清单，给一个新客户建一份**新方案**。
 * 新方案是新房子：设计器里的户型图 / 房间轮廓 / 点位坐标一律不继承
 * （坐标是相对某张户型图的像素位置，换房子就完全没意义），只保留房间名与产品清单。
 */
@Schema(description = "管理后台 - 套用模板 Request VO")
@Data
public class PlanTemplateApplyReqVO {

    @Schema(description = "模板 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "模板不能为空")
    private Long templateId;

    @Schema(description = "客户 id", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "客户不能为空")
    private Long customerId;

    @Schema(description = "新方案名称", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "大锅小区 3-1802 全屋智能方案")
    @NotEmpty(message = "方案名称不能为空")
    private String name;

    @Schema(description = "项目名称；不传时沿用模板的")
    private String projectName;

    @Schema(description = "方案说明；不传时沿用模板的")
    private String description;
}
