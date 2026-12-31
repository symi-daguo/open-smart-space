/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 结存归档分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class FinanceBalancePageReqVO extends PageParam {

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "账期 YYYY-MM", example = "yyyy-MM")
    private String period;

    @Schema(description = "状态：0 未归档（含已撤销归档） 1 已归档")
    private Integer status;
}
