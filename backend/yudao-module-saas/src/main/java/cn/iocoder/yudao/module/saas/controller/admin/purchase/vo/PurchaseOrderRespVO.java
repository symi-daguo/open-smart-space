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

@Schema(description = "管理后台 - 采购单 Response VO")
@Data
public class PurchaseOrderRespVO {

    private Long id;
    private Long deptId;
    private String orderNo;
    private Long supplierId;
    /** 供应商名称（联表填充） */
    private String supplierName;
    private Long warehouseId;
    private Integer status;
    private BigDecimal totalAmount;
    /** 已收数量 = sum(明细 receivedQty)，后端汇总 */
    private Integer receivedQty;
    private LocalDate expectDate;
    private String remark;

    /** 明细行数（列表页显示「3 项」用） */
    private Integer itemCount;
    private LocalDateTime createTime;

    private List<ItemVO> items;

    @Data
    public static class ItemVO {
        private Long id;
        private Long productId;
        private String productName;
        private String productModel;
        private String unit;
        private Integer quantity;
        private String batchNo;
        private BigDecimal price;
        private BigDecimal amount;
        private Integer receivedQty;
        private String remark;
    }
}
