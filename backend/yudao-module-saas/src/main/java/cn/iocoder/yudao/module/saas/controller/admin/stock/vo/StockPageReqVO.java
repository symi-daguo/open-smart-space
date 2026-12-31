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

/**
 * 库存查询分页 VO
 *
 * 余额页与流水页共用一个 VO：两个页面本来就共享 warehouseId / productId / batchNo，
 * 多出来的字段各自忽略。比起两个几乎一样的 VO，一个更省事，也不会两处筛选条件写歪。
 */
@Schema(description = "管理后台 - 库存余额/流水分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockPageReqVO extends PageParam {

    @Schema(description = "仓库编号")
    private Long warehouseId;

    @Schema(description = "产品编号")
    private Long productId;

    @Schema(description = "批次号（模糊）")
    private String batchNo;

    // ========== 余额页专用 ==========

    @Schema(description = "只看预警（quantity < alarm_qty）", example = "true")
    private Boolean warningOnly;

    // ========== 流水页专用 ==========

    @Schema(description = "单据类型：IN / OUT / TRANSFER / PICKOUT")
    private String bizType;

    @Schema(description = "来源单据类型：1 采购 2 项目 3 调拨 4 盘点 5 其他")
    private Integer sourceType;

    @Schema(description = "来源单号（模糊），例如采购单号 CG202610290001")
    private String bizNo;

    @Schema(description = "方向：1 入库 2 出库")
    private Integer direction;

    @Schema(description = "创建时间区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
