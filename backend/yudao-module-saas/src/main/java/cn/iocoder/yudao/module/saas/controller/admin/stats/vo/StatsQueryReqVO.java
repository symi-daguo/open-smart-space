/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 数据统计 - 通用查询条件
 *
 * 五个统计页共用同一套筛选：日期区间 + 门店。
 *
 * 日期用 LocalDate 而不是 LocalDateTime：客户看统计是按「日」看的，
 * 让前端传时分秒只会多一个出错的地方。真正的时刻边界由 Service 换算成
 * [startDate 00:00:00, endDate+1 00:00:00) 的左闭右开区间 —— 用 &lt;= endDate
 * 会漏掉当天最后一秒的数据，这是统计报表最常见的错账来源。
 *
 * 两个字段都为空时默认本月（1 号到今天）。
 */
@Schema(description = "管理后台 - 数据统计查询条件")
@Data
public class StatsQueryReqVO {

    @Schema(description = "开始日期（含），yyyy-MM-dd；不传默认本月 1 号", example = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    @Schema(description = "结束日期（含），yyyy-MM-dd；不传默认今天", example = "yyyy-MM-dd")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;

    @Schema(description = "门店（部门）编号；不传表示全部门店", example = "101")
    private Long deptId;

}
