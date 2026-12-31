/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 要货单 Response VO
 *
 * 列表页不带 items 与 logs（一页 20 张单再各带几十行明细会撑爆响应），
 * 只有详情接口带；列表页展示的是 DO 上的 itemCount / totalAmount 冗余字段。
 */
@Schema(description = "管理后台 - 要货单 Response VO")
@Data
public class PurchaseRequisitionRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "要货单号")
    private String reqNo;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "项目编号")
    private Long projectId;
    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "供应商编号")
    private Long supplierId;
    @Schema(description = "供应商名称")
    private String supplierName;

    @Schema(description = "需求日期")
    private LocalDate requireDate;

    @Schema(description = "申请人编号")
    private Long applicantId;
    @Schema(description = "申请人姓名")
    private String applicantName;

    @Schema(description = "状态：1 草稿 2 待审批 3 已通过 4 已驳回 5 已转采购")
    private Integer status;
    @Schema(description = "状态文案，前端直接展示")
    private String statusLabel;

    @Schema(description = "审批人编号")
    private Long approverId;
    @Schema(description = "审批人姓名")
    private String approverName;
    @Schema(description = "审批时间")
    private LocalDateTime approveTime;
    @Schema(description = "审批意见")
    private String approveOpinion;

    @Schema(description = "转单生成的采购单号")
    private String convertedOrderNo;
    @Schema(description = "转单时间")
    private LocalDateTime convertedTime;

    @Schema(description = "明细行数")
    private Integer itemCount;
    @Schema(description = "期望金额合计")
    private BigDecimal totalAmount;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "明细，仅详情接口返回")
    private List<ItemVO> items;
    @Schema(description = "审批留痕，仅详情接口返回")
    private List<PurchaseApprovalLogRespVO> logs;

    @Schema(description = "要货明细行")
    @Data
    public static class ItemVO {
        private Long id;
        private Long productId;
        private String productName;
        private String productModel;
        private String unit;
        private Integer quantity;
        private BigDecimal expectPrice;
        private BigDecimal amount;
        private String remark;
    }

}
