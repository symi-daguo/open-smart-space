/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 结存归档 Request VO")
@Data
public class FinanceBalanceArchiveReqVO {

    @Schema(description = "部门编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    @NotNull(message = "归档必须指定部门")
    private Long deptId;

    @Schema(description = "账期 YYYY-MM", requiredMode = Schema.RequiredMode.REQUIRED, example = "yyyy-MM")
    @NotEmpty(message = "账期不能为空")
    private String period;
}
