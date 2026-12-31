/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 方案 Response VO")
@Data
public class PlanRespVO {

    private Long id;
    private Long deptId;
    private Long customerId;
    /** 客户姓名（联表填充） */
    private String customerName;
    private String customerPhone;
    private String projectName;
    private String planNo;
    private String name;
    private String description;
    private Integer status;

    private BigDecimal totalAmount;
    private BigDecimal discount;
    private BigDecimal finalAmount;
    private Boolean isTemplate;
    private LocalDateTime createTime;

    /** 与 A 侧 AI 工作台对接的扩展字段（v1.2.0 B-1） */
    private String aiExtPlanId;
    private String aiCoverUrl;
    private LocalDateTime aiSyncedAt;

    private List<RoomVO> rooms;
    private List<ItemVO> items;

    @Data
    public static class RoomVO {
        private Long id;
        private String name;
        private Integer sort;
    }

    @Data
    public static class ItemVO {
        private Long id;
        private Long roomId;
        private String roomName;
        private Long productId;
        private String productName;
        private String productModel;
        private String unit;
        private Integer quantity;
        private BigDecimal originPrice;
        private BigDecimal finalPrice;
        private BigDecimal amount;
        private Boolean isGift;
        private String remark;
    }
}
