/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 批次台账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockBatchPageReqVO extends PageParam {

    @Schema(description = "产品编号")
    private Long productId;

    @Schema(description = "仓库编号")
    private Long warehouseId;

    @Schema(description = "批次号（模糊）", example = "20261029A")
    private String batchNo;

    @Schema(description = "是否包含 0 库存的批次，默认 false")
    private Boolean includeZero;

}
