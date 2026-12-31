/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.brand.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 品牌配置 Save Request VO
 *
 * 校验规则对齐「白标要能随便换」这个前提：
 * 只有品牌名称必填（其余都有默认值或可空），但要限长度，
 * 不然侧栏 Logo 区会被超长名字撑破版。
 */
@Schema(description = "管理后台 - 品牌配置 Save Request VO")
@Data
public class BrandConfigSaveReqVO {

    @Schema(description = "品牌名称（平台全称）", requiredMode = Schema.RequiredMode.REQUIRED, example = "智能空间平台")
    @NotEmpty(message = "品牌名称不能为空")
    @Size(max = 16, message = "品牌名称不能超过 16 字，否则侧栏 Logo 区会破版")
    private String brandName;

    @Schema(description = "品牌简称（logo 文字）", example = "智能空间平台")
    @Size(max = 8, message = "品牌简称不能超过 8 字")
    private String brandShort;

    @Schema(description = "标语")
    @Size(max = 64, message = "标语不能超过 64 字")
    private String slogan;

    @Schema(description = "公司主体全称")
    @Size(max = 128, message = "公司名称不能超过 128 字")
    private String companyName;

    @Schema(description = "浅色底 Logo")
    private String logoLight;

    @Schema(description = "深色底 Logo")
    private String logoDark;

    @Schema(description = "方形标记")
    private String logoMark;

    @Schema(description = "浏览器标签图标")
    private String favicon;

    @Schema(description = "登录页背景图")
    private String loginBg;

    @Schema(description = "色彩配置 JSON", example = "{\"primary\":\"#4F46E5\",\"primaryEnd\":\"#6D3BEF\"}")
    private String colorConfig;

    @Schema(description = "预设主题编码：default / catering / wellness / hotel", example = "default")
    @Pattern(regexp = "^(default|catering|wellness|hotel)?$",
            message = "主题编码只能是 default / catering / wellness / hotel")
    private String themeCode;

    @Schema(description = "版权文案")
    @Size(max = 128, message = "版权文案不能超过 128 字")
    private String copyright;

    @Schema(description = "备案号")
    @Size(max = 64, message = "备案号不能超过 64 字")
    private String icpNo;

    @Schema(description = "客服电话")
    @Size(max = 32, message = "客服电话不能超过 32 字")
    private String contactPhone;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;
}
