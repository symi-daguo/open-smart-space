/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 客户标记流失（丢单）Request VO
 */
@Schema(description = "管理后台 - 客户标记流失 Request VO")
@Data
public class CustomerLoseReqVO {

    @Schema(description = "客户编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "客户不能为空")
    private Long id;

    @Schema(description = "丢单原因：price 价格 / competitor 竞品 / budget 预算 / delay 拖延 / no_need 无需求 / other 其他",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请选择丢单/流失原因")
    @Size(max = 64, message = "丢单原因不能超过 64 字")
    private String lostReason;

    @Schema(description = "丢单补充说明（可选）")
    @Size(max = 500, message = "丢单说明不能超过 500 字")
    private String lostNote;
}
