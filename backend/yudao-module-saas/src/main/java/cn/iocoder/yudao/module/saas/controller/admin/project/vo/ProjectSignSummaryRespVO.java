/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 项目签约看板 Response VO
 *
 * 口径（每一格都能用一条 SQL 复算，避免「看板数字和列表行数对不上」）：
 *   已签约 / 签约中 / 未签约：按 prj_project.sign_status 数，排除 4 已作废的项目
 *   本月签约数：sign_status = 3 且 sign_time 落在本月
 *   签约总金额：已签约项目 → 其合同已签署（status = 3 且 content_hash 非空）→ 取方案的 final_amount 之和
 *
 * 为什么金额走方案而不是合同：合同表里没有金额列（金额是模板字段，key 由各租户自定），
 * 方案表的 final_amount 才是唯一一处结构化的成交金额。
 */
@Schema(description = "管理后台 - 项目签约看板 Response VO")
@Data
public class ProjectSignSummaryRespVO {

    @Schema(description = "已签约项目数", example = "12")
    private Long signedCount;

    @Schema(description = "未签约项目数", example = "8")
    private Long unsignedCount;

    @Schema(description = "签约中项目数", example = "3")
    private Long signingCount;

    @Schema(description = "本月签约数（按 sign_time）", example = "5")
    private Long monthSignedCount;

    @Schema(description = "签约总金额（已签署合同的方案成交额之和）", example = "1280000.00")
    private BigDecimal signedAmount;

}
