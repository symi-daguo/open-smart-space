/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 审批留痕 Response VO
 *
 * 要货单 / 采购单 / 合同共用：三者都在详情页展示同一条时间轴，
 * 字段完全一致，没必要每个模块再写一份。
 *
 * actionLabel 由后端给出：动作枚举散落在三个 Service 里，
 * 让前端再维护一份映射，早晚会和后端对不上。
 */
@Schema(description = "管理后台 - 采购审批留痕 Response VO")
@Data
public class PurchaseApprovalLogRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "单据类型：1 要货单 2 采购单 3 合同")
    private Integer docType;

    @Schema(description = "单据编号")
    private Long docId;

    @Schema(description = "单据号")
    private String docNo;

    @Schema(description = "动作")
    private Integer action;
    @Schema(description = "动作文案")
    private String actionLabel;

    @Schema(description = "操作人编号")
    private Long operatorId;
    @Schema(description = "操作人姓名")
    private String operatorName;

    @Schema(description = "意见 / 说明")
    private String opinion;

    @Schema(description = "变更前金额（合同金额变更时有值）")
    private BigDecimal amountBefore;
    @Schema(description = "变更后金额（合同金额变更时有值）")
    private BigDecimal amountAfter;

    @Schema(description = "时间")
    private LocalDateTime createTime;

}
