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
 * 管理后台 - 处理分享回执 Request VO
 */
@Schema(description = "管理后台 - 处理分享回执 Request VO")
@Data
public class PlanShareReceiptHandleReqVO {

    @Schema(description = "回执编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "回执编号不能为空")
    private Long id;

    @Schema(description = "处理备注（例如：已电话沟通，约周六到店）", example = "已电话沟通，约周六到店")
    @Size(max = 255, message = "处理备注最多 255 字")
    private String handleRemark;
}