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

@Schema(description = "管理后台 - 采购合同 Response VO")
@Data
public class PurchaseContractRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "合同号")
    private String contractNo;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "供应商编号")
    private Long supplierId;
    @Schema(description = "供应商名称")
    private String supplierName;

    @Schema(description = "合同金额")
    private BigDecimal amount;
    @Schema(description = "已占用金额（关联采购单合计，不含已取消）")
    private BigDecimal usedAmount;
    @Schema(description = "剩余可用金额 = amount - usedAmount")
    private BigDecimal remainAmount;

    @Schema(description = "签订日期")
    private LocalDate signDate;
    @Schema(description = "有效期-起")
    private LocalDate validFrom;
    @Schema(description = "有效期-止")
    private LocalDate validTo;

    @Schema(description = "附件地址")
    private String attachmentUrl;

    @Schema(description = "状态：1 草稿 2 生效 3 已完结 4 已终止")
    private Integer status;
    @Schema(description = "状态文案")
    private String statusLabel;

    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "关联的采购单，仅详情接口返回")
    private List<OrderVO> orders;
    @Schema(description = "审批/金额变更留痕，仅详情接口返回")
    private List<PurchaseApprovalLogRespVO> logs;

    @Schema(description = "关联采购单摘要")
    @Data
    public static class OrderVO {
        private Long id;
        private String orderNo;
        private BigDecimal totalAmount;
        private Integer status;
    }

}
