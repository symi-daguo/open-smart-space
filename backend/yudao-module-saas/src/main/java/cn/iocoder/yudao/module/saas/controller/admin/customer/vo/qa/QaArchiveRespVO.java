/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 客户问答归档 Response VO")
@Data
public class QaArchiveRespVO {

    private Long id;

    private Long customerId;
    private String customerName;

    private Long projectId;
    private String projectName;

    private Long receptionId;

    private String source;
    private String sourceLabel;

    private Long sessionId;

    private String question;
    private String answer;

    /** 引用来源 JSON 原文（[{title,content,score}]）或 null */
    private String refs;

    private Long deptId;
    private Long creatorId;
    private LocalDateTime createTime;
}