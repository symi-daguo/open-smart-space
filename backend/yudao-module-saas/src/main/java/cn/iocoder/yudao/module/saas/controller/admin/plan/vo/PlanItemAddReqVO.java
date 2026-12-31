/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 管理后台 - 设计器新增点位 Request VO
 *
 * 「从产品面板拖一个产品到画布」走这里：一次同时创建 plan_item 明细 + 写坐标，
 * 而不是「先建明细再拖位置」—— 分两步做的话，中途失败会在清单里留下一个无坐标的孤儿行。
 *
 * 价格规则与 PlanService.calculate 保持一致（市场价 × 方案折扣，且不得击穿最低零售价），
 * 拒绝规则也一致：击穿就是亏钱，直接拒绝并报出差额依据。
 */
@Schema(description = "管理后台 - 设计器新增点位 Request VO")
@Data
public class PlanItemAddReqVO {

    @Schema(description = "方案编号")
    @NotNull(message = "方案编号不能为空")
    private Long planId;

    @Schema(description = "房间编号（点位靠房间挂到户型图上，必填）")
    @NotNull(message = "请先选择房间再放置点位")
    private Long roomId;

    @Schema(description = "产品编号")
    @NotNull(message = "请选择产品")
    private Long productId;

    @Schema(description = "数量，默认 1")
    // 与 PlanSaveReqVO.Item 同一套口径：不传按 1，传 0 或负数必须报错
    @Min(value = 1, message = "数量至少为 1")
    private Integer quantity;

    @Schema(description = "点位中心 X（原图像素）")
    @NotNull(message = "点位横坐标不能为空")
    private BigDecimal x;

    @Schema(description = "点位中心 Y（原图像素）")
    @NotNull(message = "点位纵坐标不能为空")
    private BigDecimal y;

    @Schema(description = "点位类型：1 灯 / 2 开关 / 3 插座 / 4 传感器 / 5 窗帘 / 6 空调 / 7 面板 / 8 其他")
    private Integer pointType;

    @Schema(description = "旋转角度 0-359")
    private Integer rotation;

    @Schema(description = "前端图标标识，如 light-ceiling")
    private String iconKey;
}
