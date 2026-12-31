/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 价格等级新增/修改 Request VO")
@Data
public class PriceLevelSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    @Schema(description = "等级名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "金牌代理")
    @NotEmpty(message = "等级名称不能为空")
    private String name;

    @Schema(description = "等级编码，租户内唯一", requiredMode = Schema.RequiredMode.REQUIRED, example = "GOLD")
    @NotEmpty(message = "等级编码不能为空")
    private String code;

    @Schema(description = "折扣率 0.01~1.00（0.85 表示八五折）",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "0.85")
    @NotNull(message = "折扣率不能为空")
    private BigDecimal discountRate;

    @Schema(description = "是否默认等级（租户内只能有一个）", example = "false")
    private Boolean isDefault;

    @Schema(description = "排序，越小越靠前", example = "10")
    private Integer sort;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;

    @Schema(description = "备注")
    private String remark;

}
