/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 一键下单「向导第 1/2 步」的预览 VO
 *
 * 一次请求把向导前两步需要的全部东西取回来：
 *   方案头（含是否已下过单）+ 按房间分组的点位 + 每个产品的库存与缺口。
 *
 * 为什么合成一个接口而不是三个：
 *   拆成 plan/get + stock-check + 两个「查单据」的话，前端要发 4 个请求、
 *   还要自己 join 三份结果；而它们本来就来自同一批行，服务端 join 一次更省也更快。
 *
 * 不复用 PlanRespVO 的原因：那个 VO 是方案编辑页的契约（含 cost/discount 等编辑字段），
 * 下单向导只需要「点位 + 库存」，塞进去会让编辑页的 VO 背上库存字段。
 */
@Schema(description = "管理后台 - 方案下单预览 VO")
@Data
public class PlanConvertPreviewRespVO {

    private Long planId;
    private String planNo;
    private String planName;
    private Long customerId;
    private String customerName;
    private Integer status;
    private String statusLabel;

    /** 是否允许下单；false 时 blockReason 一定有值，前端据此禁用「下一步」 */
    private Boolean convertible;
    private String blockReason;

    @Schema(description = "方案应付合计（含安装调试费，仅作展示）")
    private BigDecimal finalAmount;

    /** 已生成的单据（幂等回显：前端直接显示「已生成 XSxxx」并禁掉下单按钮） */
    private Long saleOrderId;
    private String saleOrderNo;
    private Long projectOutId;
    private String projectOutNo;

    @Schema(description = "方案已关联的项目 id（为空表示需要用户选项目）")
    private Long projectId;
    private String projectName;

    private Integer totalItems;
    private Integer totalQty;
    @Schema(description = "库存不足的产品数")
    private Integer shortageCount;

    @Schema(description = "按房间分组的点位")
    private List<Room> rooms;

    @Data
    public static class Room {
        private Long roomId;
        private String roomName;
        private List<Item> items;
    }

    @Data
    public static class Item {
        private Long itemId;
        private Long productId;
        private String productName;
        private String productModel;
        private String unit;
        /** 点位类型（当前取产品类别名） */
        private String pointType;

        private Integer quantity;
        private BigDecimal finalPrice;
        private BigDecimal amount;
        private Boolean isGift;
        private String remark;

        /** 该产品（不分房间）的现有库存与缺口，用于行内标红 */
        private Integer stockQty;
        private Integer gapQty;
        private Boolean shortage;
    }
}
