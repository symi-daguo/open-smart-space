/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 接待转写校对 Request VO")
@Data
public class TranscriptUpdateReqVO {
    @NotNull(message = "转写记录编号不能为空")
    private Long id;
    @NotBlank(message = "校对后的转写内容不能为空")
    private String editedTranscript;
    @Size(max = 1000)
    private String summary;
    private Integer status;
}