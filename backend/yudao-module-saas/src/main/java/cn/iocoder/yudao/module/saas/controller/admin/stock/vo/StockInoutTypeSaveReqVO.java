/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 出入库类型 新增/修改 Request VO
 *
 * code 只在新增时生效：内置项的 code 写进过历史流水，改掉就再也对不上号，
 * Service 层对 built_in 的记录会忽略 code，只改名称/排序/启用。
 */
@Schema(description = "管理后台 - 出入库类型 新增/修改 Request VO")
@Data
public class StockInoutTypeSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "类型编码，与库存流水的 biz_type 对应，例如 IN / OUT / RETURN_IN",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "RETURN_IN")
    @NotBlank(message = "类型编码不能为空")
    @Size(max = 32, message = "类型编码不能超过 32 个字符")
    private String code;

    @Schema(description = "类型名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "退货入库")
    @NotBlank(message = "类型名称不能为空")
    @Size(max = 32, message = "类型名称不能超过 32 个字符")
    private String name;

    @Schema(description = "方向：1 入 2 出", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择方向")
    @Min(value = 1, message = "方向只能是 1（入）或 2（出）")
    @Max(value = 2, message = "方向只能是 1（入）或 2（出）")
    private Integer direction;

    @Schema(description = "排序，越小越靠前", example = "10")
    private Integer sort;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    @Min(value = 0, message = "状态只能是 0（启用）或 1（停用）")
    @Max(value = 1, message = "状态只能是 0（启用）或 1（停用）")
    private Integer status;

}
