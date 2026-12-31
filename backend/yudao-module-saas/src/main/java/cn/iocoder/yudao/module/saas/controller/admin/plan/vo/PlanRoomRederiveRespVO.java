/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 房间轮廓重算结果")
@Data
public class PlanRoomRederiveRespVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long planId;

    @Schema(description = "重算成功的房间（含净轮廓顶点，原图像素）")
    private List<RoomVO> rooms;

    @Schema(description = "成功重算的房间数", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer derived;

    @Schema(description = "推导失败、保留原轮廓的房间数", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer fallback;

    @Schema(description = "耗时（毫秒）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long elapsedMs;

    @Schema(description = "房间重算结果")
    @Data
    public static class RoomVO {

        @Schema(description = "房间名")
        private String name;

        @Schema(description = "净面积（㎡）")
        private BigDecimal areaSqm;

        @Schema(description = "净轮廓顶点（原图像素，与 rect 同一坐标系）")
        private List<PlanDesignerRespVO.PointVO> vertices;
    }
}
