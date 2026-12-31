/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 收支科目 新增/修改 Request VO
 *
 * code 只在新增时真正生效：内置项的 code 写进过历史凭证，改掉就再也对不上号，
 * Service 层对 built_in 的记录会忽略 code，只改名称/排序/启用。
 */
@Schema(description = "管理后台 - 收支科目 新增/修改 Request VO")
@Data
public class FinanceSubjectSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "科目编码，即写进凭证收支类别的值", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "回款")
    @NotBlank(message = "科目编码不能为空")
    @Size(max = 32, message = "科目编码不能超过 32 个字符")
    private String code;

    @Schema(description = "科目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "回款")
    @NotBlank(message = "科目名称不能为空")
    @Size(max = 32, message = "科目名称不能超过 32 个字符")
    private String name;

    @Schema(description = "方向：1 收入 2 支出", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择方向")
    @Min(value = 1, message = "方向只能是 1（收入）或 2（支出）")
    @Max(value = 2, message = "方向只能是 1（收入）或 2（支出）")
    private Integer direction;

    @Schema(description = "上级科目编号；为空表示一级科目", example = "1001")
    private Long parentId;

    @Schema(description = "排序，越小越靠前", example = "10")
    private Integer sort;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    @Min(value = 0, message = "状态只能是 0（启用）或 1（停用）")
    @Max(value = 1, message = "状态只能是 0（启用）或 1（停用）")
    private Integer status;

}
