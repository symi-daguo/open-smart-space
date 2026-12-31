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

@Schema(description = "管理后台 - 项目出货单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockProjectOutPageReqVO extends PageParam {

    @Schema(description = "出货单号（模糊）", example = "XM20261029")
    private String outNo;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "仓库编号")
    private Long warehouseId;

    @Schema(description = "状态：1 草稿 2 待出货 3 已出货")
    private Integer status;

    @Schema(description = "创建时间区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
