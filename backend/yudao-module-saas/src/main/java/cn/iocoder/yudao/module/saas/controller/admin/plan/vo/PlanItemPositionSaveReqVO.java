/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 管理后台 - 点位坐标保存 Request VO
 *
 * 单点拖拽结束调一次（PUT /item/position），整页保存调批量的（PUT /item/positions）。
 * 两者共用这个 VO，批量接口的入参就是本类的数组。
 *
 * 为什么不把坐标塞进方案 update 里：拖一下点位就把整单房间明细删了重建，
 * 一次网络抖动或校验失败，用户刚摆好的 40 个点位全没了。
 */
@Schema(description = "管理后台 - 点位坐标保存 Request VO")
@Data
public class PlanItemPositionSaveReqVO {

    @Schema(description = "点位（明细）编号")
    @NotNull(message = "点位编号不能为空")
    private Long itemId;

    @Schema(description = "点位中心 X（原图像素）")
    @NotNull(message = "点位横坐标不能为空")
    private BigDecimal x;

    @Schema(description = "点位中心 Y（原图像素）")
    @NotNull(message = "点位纵坐标不能为空")
    private BigDecimal y;

    @Schema(description = "旋转角度 0-359，不传按 0 存")
    private Integer rotation;

    /**
     * 点位图标标识，来自 product_point_icon.icon_key。
     *
     * 之前拖拽时前端一直带着这个字段，但 VO 里没有它 —— Jackson 直接忽略，
     * 落库的 icon_key 永远是 null，画布只能按 point_type 画一个通用图标。
     * 结果是「点位图图标库」这个功能建了表、配了数据，画布上却完全看不出来。
     *
     * 不传 = 保持原图标（只拖动时不该把图标重置掉）；传空串 = 清成默认图标。
     */
    @Schema(description = "点位图标标识（不传保持原值）", example = "light_ceiling")
    private String iconKey;
}
