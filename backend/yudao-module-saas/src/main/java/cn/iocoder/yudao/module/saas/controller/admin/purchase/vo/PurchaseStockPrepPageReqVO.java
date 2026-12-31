/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 备货单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseStockPrepPageReqVO extends PageParam {

    @Schema(description = "备货单号（模糊）", example = "BH20261029")
    private String prepNo;

    @Schema(description = "备货仓库编号")
    private Long warehouseId;

    @Schema(description = "状态：1 草稿 2 备货中 3 已入库 4 已作废")
    private Integer status;

    @Schema(description = "创建时间-起")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeBegin;

    @Schema(description = "创建时间-止")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeEnd;

    /** 部门编号：Service 用 DeptScopeUtils 收束后回填，前端传值不作数 */
    @Schema(description = "部门编号（服务端收束，前端传值不作数）")
    private Long deptId;

}
