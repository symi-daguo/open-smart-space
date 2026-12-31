/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 空间对象变换覆盖保存请求 VO（spec §5 /object/transform）
 *
 * 坐标范围：anchor -10000~10000；旋转 -360~360 度；缩放 0.001~1000。
 * 未覆盖字段回退 manifest 默认值（anchor=0、rot=0、scale=1、source=manifest、revision=0）。
 */
@Data
@Schema(description = "空间对象变换覆盖保存请求")
public class SpaceTransformSaveReqVO {

    @NotNull(message = "空间包编号不能为空")
    @Schema(description = "所属空间包编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long packageId;

    @NotBlank(message = "对象标识不能为空")
    @Schema(description = "包内对象标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private String objectId;

    @Schema(description = "锚点 X（米，-10000~10000）")
    private BigDecimal anchorX;

    @Schema(description = "锚点 Y（米，-10000~10000）")
    private BigDecimal anchorY;

    @Schema(description = "锚点 Z（米，-10000~10000）")
    private BigDecimal anchorZ;

    @Schema(description = "嵌套锚点对象 {x,y,z}；非空时优先于扁平 anchorX/Y/Z")
    private Anchor anchor;

    @Schema(description = "绕 X 轴旋转角（度，-360~360）")
    private BigDecimal rotX;

    @Schema(description = "绕 Y 轴旋转角（度，-360~360）；rotYDeg 与 rotY 二选一，优先 rotY")
    private BigDecimal rotY;

    @Schema(description = "绕 Z 轴旋转角（度，-360~360）")
    private BigDecimal rotZ;

    @Schema(description = "绕 Y 轴旋转角（度），等价 rotY")
    private BigDecimal rotYDeg;

    @Schema(description = "X 缩放系数（0.001~1000）")
    private BigDecimal scaleX;

    @Schema(description = "Y 缩放系数（0.001~1000）")
    private BigDecimal scaleY;

    @Schema(description = "Z 缩放系数（0.001~1000）")
    private BigDecimal scaleZ;

    @Schema(description = "提交时的记录版本号；用于乐观锁冲突校验")
    private Integer expectedRevision;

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
