/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 客户自定义字段定义 Response VO
 */
@Schema(description = "管理后台 - 客户自定义字段定义 Response VO")
@Data
public class CustomerFieldDefRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "字段编码", example = "house_area")
    private String fieldKey;

    @Schema(description = "字段名称", example = "房屋面积")
    private String fieldName;

    @Schema(description = "字段类型：text / number / date / select / multiselect", example = "number")
    private String fieldType;

    @Schema(description = "选项列表")
    private List<String> options;

    @Schema(description = "是否必填")
    private Boolean required;

    @Schema(description = "PC 端是否显示")
    private Boolean visibleWeb;

    @Schema(description = "小程序端是否显示")
    private Boolean visibleMp;

    @Schema(description = "排序值，小的在前")
    private Integer sort;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
