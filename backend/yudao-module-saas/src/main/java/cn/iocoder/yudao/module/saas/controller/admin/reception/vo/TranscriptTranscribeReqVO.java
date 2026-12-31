/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 接待语音转写 Request VO")
@Data
public class TranscriptTranscribeReqVO {
    @NotNull(message = "接待编号不能为空")
    private Long receptionId;
    @Size(max = 255)
    private String audioName;
    @Size(max = 500)
    private String audioUrl;
    @Size(max = 32)
    private String provider;
    @Size(max = 1000)
    private String summary;
}