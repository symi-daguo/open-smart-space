/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - SN 台账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockSnPageReqVO extends PageParam {

    @Schema(description = "SN 码（模糊）", example = "SN2026102900001")
    private String snCode;

    @Schema(description = "产品编号")
    private Long productId;

    @Schema(description = "仓库编号")
    private Long warehouseId;

    @Schema(description = "状态：1 在库 2 已出库 3 已退回 4 已报废")
    private Integer status;

    @Schema(description = "出库单据号（模糊）", example = "XS20261029")
    private String outBizNo;

}
