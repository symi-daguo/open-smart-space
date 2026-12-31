/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 离职转移 Request VO
 *
 * 业务场景：业务员离职，他名下的客户和在建项目要整体交接给接手人。
 * 注意 transferCustomer / transferProject 允许单独执行 ——
 * 有时候只是「项目换项目经理」，客户归属不动。
 */
@Schema(description = "管理后台 - 离职转移 Request VO")
@Data
public class CustomerTransferReqVO {

    @Schema(description = "原业务员（离职人）", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "请选择原业务员")
    private Long fromUserId;

    @Schema(description = "新业务员（接手人）", requiredMode = Schema.RequiredMode.REQUIRED, example = "101")
    @NotNull(message = "请选择接手人")
    private Long toUserId;

    @Schema(description = "是否转移客户", example = "true")
    private Boolean transferCustomer;

    @Schema(description = "是否转移项目（含项目经理与项目所属客户）", example = "true")
    private Boolean transferProject;
}
