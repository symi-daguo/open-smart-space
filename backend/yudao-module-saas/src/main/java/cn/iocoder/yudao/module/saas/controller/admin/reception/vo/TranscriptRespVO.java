/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 接待转写 Response VO")
@Data
public class TranscriptRespVO {
    private Long id;
    private Long receptionId;
    private String provider;
    private String audioName;
    private String audioUrl;
    private String transcript;
    private String editedTranscript;
    private String summary;
    private Integer status;
    private String statusLabel;
    private String errorMsg;
    private Integer durationSec;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}