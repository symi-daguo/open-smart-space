/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客户跟进记录新增 Request VO
 */
@Schema(description = "管理后台 - 客户跟进记录新增 Request VO")
@Data
public class CustomerFollowSaveReqVO {

    @Schema(description = "客户编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "客户不能为空")
    private Long customerId;

    @Schema(description = "关联接待编号（可选）")
    private Long receptionId;

    @Schema(description = "跟进方式：phone 电话 / wechat 微信 / visit 到店/上门 / other 其他", example = "phone")
    @Size(max = 16, message = "跟进方式不能超过 16 字")
    private String followType;

    @Schema(description = "跟进内容", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "跟进内容不能为空")
    @Size(max = 2000, message = "跟进内容不能超过 2000 字")
    private String content;

    @Schema(description = "下次跟进时间（可选）")
    private LocalDateTime nextFollowTime;
}
