/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 需求确认单 Response VO")
@Data
public class RequirementRespVO {
    private Long id;
    private Long receptionId;
    private Long customerId;
    private Long planId;
    private BigDecimal budgetMin;
    private BigDecimal budgetMax;
    private String houseType;
    private String rooms;
    private BigDecimal areaSqm;
    private String stylePref;
    private String smartFocus;
    private String painPoints;
    private String decisionMaker;
    private String decisionRole;
    private String timeline;
    private String mustHave;
    private String excludeItems;
    private Integer confirmStatus;
    private String confirmStatusLabel;
    private LocalDateTime confirmedTime;
    private Long confirmedBy;
    private String remark;
    private LocalDateTime updateTime;
}