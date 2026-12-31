/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 客户手动分配 Request VO
 *
 * 用于「列表页勾选若干客户 -> 分配给指定业务员」，
 * 与「捞取」的区别是：捞取只能给自己，分配可以给别人。
 */
@Schema(description = "管理后台 - 客户分配 Request VO")
@Data
public class CustomerAssignReqVO {

    @Schema(description = "客户编号列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1,2]")
    @NotEmpty(message = "请选择要分配的客户")
    private List<Long> ids;

    @Schema(description = "目标业务员（system_users.id）", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "请选择要分配给谁")
    private Long ownerId;
}
