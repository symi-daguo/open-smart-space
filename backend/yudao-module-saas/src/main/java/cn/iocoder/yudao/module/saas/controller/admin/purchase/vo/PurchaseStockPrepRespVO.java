/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 备货单 Response VO")
@Data
public class PurchaseStockPrepRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "备货单号")
    private String prepNo;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "仓库编号")
    private Long warehouseId;
    @Schema(description = "仓库名称")
    private String warehouseName;

    @Schema(description = "状态：1 草稿 2 备货中 3 已入库 4 已作废")
    private Integer status;
    @Schema(description = "状态文案")
    private String statusLabel;

    @Schema(description = "申请人编号")
    private Long applicantId;
    @Schema(description = "申请人姓名")
    private String applicantName;

    @Schema(description = "入库完成时间")
    private LocalDateTime instockTime;

    @Schema(description = "明细行数")
    private Integer itemCount;
    @Schema(description = "计划备货数量合计")
    private Integer prepQtyTotal;
    @Schema(description = "已入库数量合计")
    private Integer receivedQtyTotal;
    @Schema(description = "计划金额合计（成本价 × 计划数量）")
    private BigDecimal totalAmount;

    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "明细，仅详情接口返回")
    private List<ItemVO> items;

    @Schema(description = "备货明细行")
    @Data
    public static class ItemVO {
        private Long id;
        private Long productId;
        private String productName;
        private String productModel;
        private String unit;
        private Integer prepQty;
        private Integer receivedQty;
        private String batchNo;
        private BigDecimal costPrice;
        private String remark;
    }

}
