/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 客户设置字典选项 Response VO
 */
@Schema(description = "管理后台 - 客户设置字典选项 Response VO")
@Data
public class CustomerSettingDictRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "分组键", example = "house_type")
    private String dictKey;

    @Schema(description = "选项名称", example = "别墅")
    private String dictLabel;

    @Schema(description = "排序值")
    private Integer sort;

    @Schema(description = "是否启用：1 启用 0 停用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
