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
 * 搜索字段 Response VO
 *
 * options 在 DO 里是 jsonb 字符串（optionsJson），这里对外是 List&lt;String&gt;，
 * 编解码显式写在 Controller / Service 里，不依赖 BeanUtils 的隐式转换。
 */
@Schema(description = "管理后台 - 客户搜索字段 Response VO")
@Data
public class CustomerSearchFieldRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "筛选维度键", example = "status")
    private String fieldKey;

    @Schema(description = "筛选区显示名", example = "客户状态")
    private String fieldLabel;

    @Schema(description = "字段类型：1 文本 2 下拉 3 日期 4 数值", example = "2")
    private Integer fieldType;

    @Schema(description = "下拉候选；空表示使用系统内置选项")
    private List<String> options;

    @Schema(description = "排序值")
    private Integer sort;

    @Schema(description = "是否启用：1 启用 0 停用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
