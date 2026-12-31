/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.reception.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 客户旅程时间线 Response VO")
@Data
public class CustomerJourneyRespVO {
    private Long customerId;
    private String customerName;
    private String phoneMasked;
    private Integer itemCount;
    private List<Item> items;

    @Schema(description = "旅程节点")
    @Data
    public static class Item {
        private String type;
        private String typeLabel;
        private Long id;
        private String no;
        private String title;
        private String statusLabel;
        private BigDecimal amount;
        private String extra;
        private LocalDateTime time;
    }
}