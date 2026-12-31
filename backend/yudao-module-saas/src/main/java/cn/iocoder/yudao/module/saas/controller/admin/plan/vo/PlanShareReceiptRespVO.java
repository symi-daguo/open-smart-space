/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理后台 - 方案分享回执 Response VO
 */
@Schema(description = "管理后台 - 方案分享回执 Response VO")
@Data
public class PlanShareReceiptRespVO {

    private Long id;

    private Long shareId;

    private Long planId;

    @Schema(description = "回执类型：1=确认方案 2=有疑问 3=想调整方案 4=预约沟通")
    private Integer receiptType;

    @Schema(description = "回执类型名称")
    private String receiptTypeName;

    @Schema(description = "客户留言")
    private String content;

    @Schema(description = "联系人称呼")
    private String contactName;

    @Schema(description = "联系电话（仅管理端可见）")
    private String contactPhone;

    @Schema(description = "处理状态：0=待处理 1=已处理")
    private Integer status;

    @Schema(description = "销售处理备注")
    private String handleRemark;

    @Schema(description = "处理时间")
    private LocalDateTime handleTime;

    @Schema(description = "处理人用户编号")
    private Long handlerId;

    @Schema(description = "提交时间")
    private LocalDateTime createTime;
}