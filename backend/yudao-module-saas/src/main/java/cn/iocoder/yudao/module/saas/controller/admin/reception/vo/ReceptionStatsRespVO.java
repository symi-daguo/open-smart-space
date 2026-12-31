/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 接待工作台统计 Response VO")
@Data
public class ReceptionStatsRespVO {
    private Long total;
    private Long pending;
    private Long following;
    private Long convertedToPlan;
    private Long won;
    private Long lost;
    private Long requirementDraft;
    private Long requirementConfirmed;
}