/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客户分享页 - 提交回执 Response VO（公开接口）
 *
 * <p>只回执「提交成功」与方案当前的确认状态，不回传任何联系方式 / IP / 内部字段。
 */
@Schema(description = "客户分享页 - 提交回执 Response VO")
@Data
public class PlanShareReceiptSubmitRespVO {

    @Schema(description = "回执编号")
    private Long id;

    @Schema(description = "回执类型：1=确认方案 2=有疑问 3=想调整方案 4=预约沟通")
    private Integer receiptType;

    @Schema(description = "回执类型名称")
    private String receiptTypeName;

    @Schema(description = "提交时间")
    private LocalDateTime createTime;

    @Schema(description = "本方案是否已确认（含本次提交）")
    private Boolean confirmed;

    @Schema(description = "首次 / 最近一次确认时间（confirmed=true 时有值）")
    private LocalDateTime confirmTime;
}