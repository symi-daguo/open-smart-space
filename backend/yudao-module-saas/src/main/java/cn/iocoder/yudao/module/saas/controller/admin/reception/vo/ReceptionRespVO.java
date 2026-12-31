/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 接待登记 Response VO")
@Data
public class ReceptionRespVO {
    private Long id;
    private String receptionNo;
    private Long customerId;
    private Long projectId;
    private String projectName;
    private String customerName;
    private String mobile;
    private String source;
    private Integer status;
    private String statusLabel;
    private BigDecimal budgetMin;
    private BigDecimal budgetMax;
    private String houseType;
    private BigDecimal areaSqm;
    private String decisionMaker;
    private String demand;
    private Integer priority;
    private Long ownerUserId;
    private Long deptId;
    private String nextAction;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private RequirementRespVO requirement;
    private List<TranscriptRespVO> transcripts;
    private Integer transcriptCount;
}