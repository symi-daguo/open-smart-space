/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 客户自定义字段定义 新增 / 修改 Request VO
 */
@Schema(description = "管理后台 - 客户自定义字段定义新增/修改 Request VO")
@Data
public class CustomerFieldDefSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    /**
     * 字段编码
     *
     * 只允许小写字母开头 + 小写字母/数字/下划线：这个值会进 crm_customer_field_value.field_key，
     * 也会作为前端表单的字段名和 CSV 导出的列标识。允许中文或大写在库里不会报错，
     * 但导出到 CSV 后列名被各种工具折腾（Excel 改大小写、编码不一致），对不上账。
     */
    @Schema(description = "字段编码，租户内唯一", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "house_area")
    @NotBlank(message = "字段编码不能为空")
    @Pattern(regexp = "^[a-z][a-z0-9_]{1,63}$",
            message = "字段编码只能用小写字母开头、含小写字母/数字/下划线，长度 2-64")
    private String fieldKey;

    @Schema(description = "字段名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "房屋面积")
    @NotBlank(message = "字段名称不能为空")
    @Size(max = 64, message = "字段名称不能超过 64 字")
    private String fieldName;

    @Schema(description = "字段类型：text / number / date / select / multiselect",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "text")
    @NotBlank(message = "字段类型不能为空")
    private String fieldType;

    /** 仅 select / multiselect 需要；其它类型传了也会被服务端清空，避免留下过期选项 */
    @Schema(description = "选项列表（单选/多选必填，至少 2 个）", example = "[\"现代简约\",\"新中式\"]")
    private List<String> options;

    @Schema(description = "是否必填", example = "false")
    private Boolean required;

    @Schema(description = "PC 端是否显示", example = "true")
    private Boolean visibleWeb;

    @Schema(description = "小程序端是否显示", example = "true")
    private Boolean visibleMp;

    @Schema(description = "排序值，小的在前；新增不传时排到末尾", example = "1")
    private Integer sort;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;
}
