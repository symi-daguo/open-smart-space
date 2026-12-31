/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 通用排序项（搜索字段 / 客户设置字典共用）
 *
 * 上下移 / 拖拽结束后一次性提交整个数组 [{id, sort}]，
 * 不是「一条一条调接口改 sort」—— 后者中途失败会让顺序错乱且无法察觉。
 *
 * 两个板块的排序语义完全一样（sort 小的在前），没必要各写一个同名 VO。
 */
@Schema(description = "管理后台 - 客户配置项排序项")
@Data
public class CustomerSortItemReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "排序值，小的在前", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "排序值不能为空")
    private Integer sort;
}
