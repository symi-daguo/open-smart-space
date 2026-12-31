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

@Schema(description = "管理后台 - 采购单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseOrderPageReqVO extends PageParam {

    @Schema(description = "单号（模糊）", example = "CG20261028")
    private String orderNo;

    @Schema(description = "供应商编号")
    private Long supplierId;

    @Schema(description = "预计入库仓库")
    private Long warehouseId;

    @Schema(description = "状态：1 草稿 2 待审核 3 已审核 4 已入库 5 已取消")
    private Integer status;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "创建时间-起")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeBegin;

    @Schema(description = "创建时间-止")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeEnd;
}
