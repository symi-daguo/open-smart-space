/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 客户分享页 - 提交回执 Request VO
 *
 * <p>免登录接口的入参，任何字段都不能当「身份依据」用 —— 授权只认 URL 里的 token，
 * 这里的称呼 / 电话只是客户愿意留下的联系方式，可以不填。
 */
@Schema(description = "客户分享页 - 提交回执 Request VO")
@Data
public class PlanShareReceiptSubmitReqVO {

    @Schema(description = "回执类型：1=确认方案 2=有疑问 3=想调整方案 4=预约沟通", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择回执类型")
    private Integer receiptType;

    @Schema(description = "客户留言（可空，最长 500 字）", example = "客厅灯光想再加两路")
    @Size(max = 500, message = "留言最多 500 字")
    private String content;

    @Schema(description = "联系人称呼（可空，最长 60 字）", example = "王先生")
    @Size(max = 60, message = "联系人称呼最多 60 字")
    private String contactName;

    @Schema(description = "联系电话（可空，最长 30 字）", example = "13800138000")
    @Size(max = 30, message = "联系电话最多 30 字")
    private String contactPhone;
}