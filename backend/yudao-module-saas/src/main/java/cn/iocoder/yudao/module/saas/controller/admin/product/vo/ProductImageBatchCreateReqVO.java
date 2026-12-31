/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 批量挂图
 *
 * 主要给导入用（一行 CSV 里 3-8 个 URL），也用于前端多选上传后一次提交。
 * 第一张是主图，其余落成「其他」—— 导入时客户给的顺序就是他自己排的顺序，
 * 不要把顺序打乱后再让客户手工设主图。
 */
@Schema(description = "管理后台 - 批量挂图 Request VO")
@Data
public class ProductImageBatchCreateReqVO {

    @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "产品编号不能为空")
    private Long productId;

    @Schema(description = "图片地址列表，第一张作为主图", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "图片地址列表不能为空")
    private List<String> urls;

    @Schema(description = "图片类型：不传时第一张 1 主图、其余 5 其他", example = "5")
    private Integer imageType;

    @Schema(description = "图片分组编号（可空）")
    private Long groupId;
}
