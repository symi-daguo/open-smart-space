/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 空间对象变换覆盖响应 VO
 */
@Data
@Schema(description = "空间对象变换覆盖")
public class SpaceTransformRespVO {

    @Schema(description = "记录编号")
    private Long id;

    @Schema(description = "所属空间包编号")
    private Long packageId;

    @Schema(description = "包内对象标识")
    private String objectId;

    @Schema(description = "锚点 X（米）")
    private BigDecimal anchorX;

    @Schema(description = "锚点 Y（米）")
    private BigDecimal anchorY;

    @Schema(description = "锚点 Z（米）")
    private BigDecimal anchorZ;

    @Schema(description = "嵌套锚点对象 {x,y,z}，值同 anchorX/Y/Z")
    private Anchor anchor;

    @Schema(description = "绕 X 轴旋转角（度）")
    private BigDecimal rotX;

    @Schema(description = "绕 Y 轴旋转角（度）")
    private BigDecimal rotY;

    @Schema(description = "绕 Z 轴旋转角（度）")
    private BigDecimal rotZ;

    @Schema(description = "X 缩放系数")
    private BigDecimal scaleX;

    @Schema(description = "Y 缩放系数")
    private BigDecimal scaleY;

    @Schema(description = "Z 缩放系数")
    private BigDecimal scaleZ;

    @Schema(description = "override=人工覆盖；manifest=来自包默认值")
    private String source;

    @Schema(description = "乐观锁版本号")
    private Integer revision;

    /** 嵌套锚点 {x,y,z} */
    @Data
    @Schema(description = "嵌套锚点")
    public static class Anchor {

        @Schema(description = "锚点 X（米）")
        private BigDecimal x;

        @Schema(description = "锚点 Y（米）")
        private BigDecimal y;

        @Schema(description = "锚点 Z（米）")
        private BigDecimal z;
    }
}
