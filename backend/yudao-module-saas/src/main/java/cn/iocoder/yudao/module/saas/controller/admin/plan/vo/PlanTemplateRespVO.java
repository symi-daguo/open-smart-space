/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 方案模板 Response VO
 *
 * 除了方案本身的信息，额外带「房间数 / 产品数」——
 * 模板卡片上要显示这两个数，而它们由 plan_template_item 聚合出来
 * （PlanTemplateItemMapper#selectCounts 直接映射到本类的 id / roomCount / productCount）。
 */
@Schema(description = "管理后台 - 方案模板 Response VO")
@Data
public class PlanTemplateRespVO {

    @Schema(description = "模板 id（即 plan_main.id）")
    private Long id;

    @Schema(description = "模板名称")
    private String name;

    @Schema(description = "模板说明")
    private String description;

    @Schema(description = "房间数（去重后的房间名数量）")
    private Integer roomCount;

    @Schema(description = "产品数（去重后的产品数量）")
    private Integer productCount;

    @Schema(description = "折前总额")
    private BigDecimal totalAmount;

    @Schema(description = "折后总额")
    private BigDecimal finalAmount;

    @Schema(description = "折扣率")
    private BigDecimal discount;

    @Schema(description = "归属部门")
    private Long deptId;

    private LocalDateTime createTime;
}
