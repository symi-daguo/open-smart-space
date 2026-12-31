/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 客户自定义字段排序项
 *
 * 上下移 / 拖拽结束后一次性提交整个数组 [{id, sort}]，
 * 不是「一条一条调接口改 sort」—— 后者中途失败会让顺序错乱且无法察觉。
 */
@Schema(description = "管理后台 - 客户自定义字段排序项")
@Data
public class CustomerFieldSortReqVO {

    @Schema(description = "字段编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "字段编号不能为空")
    private Long id;

    @Schema(description = "排序值，小的在前", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "排序值不能为空")
    private Integer sort;
}
