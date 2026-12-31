/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 管理后台 - 房间轮廓保存 Request VO
 *
 * id 为空 = 在画布上新建一个房间（此时 planId 必填，房间名必填）；
 * id 非空 = 修改已有房间的轮廓/名称/面积。
 *
 * 坐标全部是**原图像素**，原点在户型图左上角。后端不做缩放换算，
 * 因为换算依赖 zoom / pan，只有前端知道；后端只负责校验「形状自洽」。
 */
@Schema(description = "管理后台 - 房间轮廓保存 Request VO")
@Data
public class PlanRoomShapeSaveReqVO {

    @Schema(description = "房间编号；空表示新建")
    private Long id;

    @Schema(description = "方案编号，新建时必填")
    private Long planId;

    @Schema(description = "所属户型图；空表示放到「未放置房间」")
    private Long floorplanId;

    @Schema(description = "房间名，如「客厅」")
    private String name;

    @Schema(description = "1 矩形 / 2 多边形")
    @NotNull(message = "轮廓类型不能为空")
    private Integer shapeType;

    @Schema(description = "矩形左上角 X")
    private BigDecimal rectX;
    @Schema(description = "矩形左上角 Y")
    private BigDecimal rectY;
    @Schema(description = "矩形宽")
    private BigDecimal rectW;
    @Schema(description = "矩形高")
    private BigDecimal rectH;

    @Schema(description = "多边形顶点，按顺时针或逆时针顺序；至少 3 个点")
    private List<Point> polygon;

    @Schema(description = "实际面积（㎡）：前端按比例尺算好传进来，后端只存不算")
    private BigDecimal areaSqm;

    @Schema(description = "排序号")
    private Integer sort;

    @Data
    public static class Point {
        private BigDecimal x;
        private BigDecimal y;
    }
}
