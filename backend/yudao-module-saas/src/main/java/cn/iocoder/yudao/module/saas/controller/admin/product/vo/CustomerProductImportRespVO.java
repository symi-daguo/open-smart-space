/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 客户产品库批量导入结果")
@Data
public class CustomerProductImportRespVO {

    @Schema(description = "新导入的条数", example = "12")
    private Integer imported;

    @Schema(description = "已在清单里、跳过的条数", example = "3")
    private Integer skipped;

    @Schema(description = "提交的总条数（去重后）", example = "15")
    private Integer total;

}
