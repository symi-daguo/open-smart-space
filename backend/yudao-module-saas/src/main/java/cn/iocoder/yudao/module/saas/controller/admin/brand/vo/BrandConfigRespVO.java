/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.brand.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 品牌配置 Response VO
 *
 * 前端启动时拉一次，注入到：
 *  - document.title（浏览器标签）
 *  - 侧栏 Logo 文字
 *  - favicon
 *  - CSS 变量（主色、强调色）
 *  - 页脚版权与备案号
 */
@Schema(description = "管理后台 - 品牌配置 Response VO")
@Data
public class BrandConfigRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "品牌名称（平台全称）", example = "智能空间平台")
    private String brandName;

    @Schema(description = "品牌简称（logo 文字）", example = "智能空间平台")
    private String brandShort;

    @Schema(description = "标语", example = "智能家居全链路数字化平台")
    private String slogan;

    @Schema(description = "公司主体全称")
    private String companyName;

    @Schema(description = "浅色底 Logo（深色图形）")
    private String logoLight;

    @Schema(description = "深色底 Logo（浅色图形）")
    private String logoDark;

    @Schema(description = "方形标记")
    private String logoMark;

    @Schema(description = "浏览器标签图标")
    private String favicon;

    @Schema(description = "登录页背景图")
    private String loginBg;

    @Schema(description = "色彩配置 JSON，如 {\"primary\":\"#4F46E5\"}")
    private String colorConfig;

    @Schema(description = "预设主题编码：default / catering / wellness / hotel")
    private String themeCode;

    @Schema(description = "版权文案")
    private String copyright;

    @Schema(description = "备案号")
    private String icpNo;

    @Schema(description = "客服电话")
    private String contactPhone;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
