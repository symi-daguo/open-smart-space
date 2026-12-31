/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 批量修改产品可见范围 Request VO")
@Data
public class ProductScopeUpdateReqVO {

    @Schema(description = "要修改的产品编号列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Long> ids;

    @Schema(description = "目标可见范围：1 私有 2 公开", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "可见范围不能为空")
    private Integer scope;

}
