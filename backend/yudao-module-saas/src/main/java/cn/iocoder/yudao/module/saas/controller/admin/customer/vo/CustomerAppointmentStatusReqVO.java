/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 门店预约 状态流转 Request VO
 *
 * expectStatus 必传是这次设计的重点：
 *   前端在按钮上带的是「我看到的当前状态」，后端用它做
 *   {@code UPDATE ... WHERE status = expectStatus} 的条件。
 *   不带这个值就只能盲写 —— 前台两个人同时点「已到店 / 已取消」时，
 *   后点的那个会静默覆盖前者。
 */
@Schema(description = "管理后台 - 门店预约状态流转 Request VO")
@Data
public class CustomerAppointmentStatusReqVO {

    @Schema(description = "预约编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "预约编号不能为空")
    private Long id;

    @Schema(description = "目标状态：2 已确认 3 已到店 4 已取消 5 爽约",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "目标状态不能为空")
    private Integer status;

    @Schema(description = "前端看到的当前状态，用于条件更新防并发覆盖",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "当前状态不能为空")
    private Integer expectStatus;
}
