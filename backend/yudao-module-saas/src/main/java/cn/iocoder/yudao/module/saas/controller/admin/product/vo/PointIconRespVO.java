/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 点位图图标 Response VO")
@Data
public class PointIconRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "图标名称", example = "吸顶灯")
    private String name;

    @Schema(description = "英文标识", example = "light-ceiling")
    private String iconKey;

    @Schema(description = "图片地址", example = "https://cdn.example.com/point-icon/light.png")
    private String imageUrl;

    @Schema(description = "SVG 源码；imageUrl 为空时前端渲染它")
    private String svgContent;

    @Schema(description = "点位类型：1 灯 2 开关 3 插座 4 传感器 5 窗帘 6 空调 7 面板 8 其他", example = "1")
    private Integer pointType;

    @Schema(description = "点位类型名称，前端直接展示", example = "灯")
    private String pointTypeName;

    @Schema(description = "排序", example = "1")
    private Integer sort;

    @Schema(description = "是否启用", example = "true")
    private Boolean enabled;

    @Schema(description = "图标集 mdi/lucide/tabler", example = "mdi")
    private String iconSet;

    @Schema(description = "中文别名，逗号分隔", example = "吸顶,主灯,客厅灯")
    private String keywords;

    @Schema(description = "是否该类型的默认图标")
    private Boolean isDefault;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
