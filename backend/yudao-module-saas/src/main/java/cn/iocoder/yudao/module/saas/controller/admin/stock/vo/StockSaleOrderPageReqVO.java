/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 销售单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockSaleOrderPageReqVO extends PageParam {

    @Schema(description = "销售单号（模糊）", example = "XS20261029")
    private String orderNo;

    @Schema(description = "客户编号")
    private Long customerId;

    @Schema(description = "仓库编号")
    private Long warehouseId;

    @Schema(description = "状态：1 草稿 2 待出库 3 已出库 4 已作废")
    private Integer status;

    @Schema(description = "创建时间区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
