/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 点位图图标新增/修改 Request VO")
@Data
public class PointIconSaveReqVO {

    @Schema(description = "编号（新增时为空）", example = "1024")
    private Long id;

    @Schema(description = "图标名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "吸顶灯")
    @NotEmpty(message = "图标名称不能为空")
    @Size(max = 64, message = "图标名称不能超过 64 个字符")
    private String name;

    /**
     * 标识必须约束成「小写字母 / 数字 / 短横线」：
     * 它会原样存进 plan_item.icon_key，也是前端按 key 匹配图标的依据。
     * 允许大写和空格的话，同一个图标会同时出现 light-ceiling / Light_Ceiling 两个 key，
     * 历史方案就匹配不上了。
     */
    @Schema(description = "英文标识（租户内唯一）", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "light-ceiling")
    @NotEmpty(message = "标识不能为空")
    @Pattern(regexp = "^[a-z0-9][a-z0-9-]{1,63}$",
            message = "标识只能用小写字母、数字和短横线（如 light-ceiling），长度 2~64")
    private String iconKey;

    @Schema(description = "图片地址（上传接口返回）", example = "https://cdn.example.com/point-icon/light.png")
    private String imageUrl;

    @Schema(description = "SVG 源码（没有图片时可直接贴矢量图）")
    private String svgContent;

    @Schema(description = "点位类型：1 灯 2 开关 3 插座 4 传感器 5 窗帘 6 空调 7 面板 8 其他",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "点位类型不能为空")
    private Integer pointType;

    @Schema(description = "排序（小的在前）", example = "1")
    private Integer sort;

    @Schema(description = "是否启用", example = "true")
    private Boolean enabled;

}
