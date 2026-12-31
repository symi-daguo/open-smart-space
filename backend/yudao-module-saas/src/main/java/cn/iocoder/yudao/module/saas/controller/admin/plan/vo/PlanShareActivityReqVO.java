/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 客户分享页 - 活动上报 Request VO（免登录，凭 token）。
 *
 * <p>只上报行为类型与轻量详情；联系方式 / 留言正文走回执接口，不在活动流里记。
 */
@Schema(description = "客户分享页 - 活动上报 Request VO")
@Data
public class PlanShareActivityReqVO {

    @Schema(description = "活动类型：page=翻页 dwell=停留", requiredMode = Schema.RequiredMode.REQUIRED, example = "page")
    @NotBlank(message = "活动类型不能为空")
    private String type;

    @Schema(description = "翻页页码（page 类型使用）", example = "1")
    private Integer pageNo;

    @Schema(description = "停留时长毫秒（dwell 类型使用）", example = "32000")
    private Integer dwellMs;

    @Schema(description = "活动详情（可空，最长 200 字）")
    @Size(max = 200, message = "活动详情最多 200 字")
    private String detail;
}
