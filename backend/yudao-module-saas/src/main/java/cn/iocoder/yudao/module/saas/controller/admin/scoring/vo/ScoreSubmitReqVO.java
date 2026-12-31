/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.scoring.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 提交打分（小程序端调用）
 *
 * <p>5 个维度固定、1-10 分、无 0 分档 —— 用 @Min/@Max 卡死在接口层，
 * 不指望前端滑块一定传对。
 */
@Schema(description = "小程序 - 提交打分 Request VO")
@Data
public class ScoreSubmitReqVO {

    @Schema(description = "租户编号（小程序没有登录态，租户从二维码参数带进来）",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "租户编号不能为空")
    private Long tenantId;

    @Schema(description = "场次编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "场次编号不能为空")
    private Long sessionId;

    @Schema(description = "微信 openid", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "openid 不能为空")
    private String openid;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "头像")
    private String avatar;

    @Schema(description = "课程专业度 1-10", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "课程专业度不能为空")
    @Min(value = 1, message = "每项最低 1 分")
    @Max(value = 10, message = "每项最高 10 分")
    private Integer d1Major;

    @Schema(description = "内容实用性 1-10", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "内容实用性不能为空")
    @Min(value = 1, message = "每项最低 1 分")
    @Max(value = 10, message = "每项最高 10 分")
    private Integer d2Practical;

    @Schema(description = "现场表达力 1-10", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "现场表达力不能为空")
    @Min(value = 1, message = "每项最低 1 分")
    @Max(value = 10, message = "每项最高 10 分")
    private Integer d3Expression;

    @Schema(description = "课件精致度 1-10", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "课件精致度不能为空")
    @Min(value = 1, message = "每项最低 1 分")
    @Max(value = 10, message = "每项最高 10 分")
    private Integer d4Courseware;

    @Schema(description = "价值启发性 1-10", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "价值启发性不能为空")
    @Min(value = 1, message = "每项最低 1 分")
    @Max(value = 10, message = "每项最高 10 分")
    private Integer d5Inspiring;
}
