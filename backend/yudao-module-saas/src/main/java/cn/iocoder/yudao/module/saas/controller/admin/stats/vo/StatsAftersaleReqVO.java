/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 售后统计查询条件
 *
 * 在「日期区间 + 门店」的通用条件上多了两个售后专属筛选：类型、状态。
 *
 * 门店（deptId）：crm_aftersale **没有 dept_id 列** —— 工单是跟着客户走的
 * （见 AftersaleServiceImpl#writeSettlementVouchers 的说明）。所以这里按门店筛时
 * 走的是「工单所属客户的门店」：crm_aftersale.customer_id → crm_customer.dept_id。
 * 客户被删除时该工单不会出现在任何门店的统计里，只会出现在「全部门店」视图中。
 */
@Schema(description = "管理后台 - 售后统计查询条件")
@Data
@EqualsAndHashCode(callSuper = true)
public class StatsAftersaleReqVO extends StatsQueryReqVO {

    @Schema(description = "售后类型编号；不传表示全部类型", example = "920000000000000001")
    private Long typeId;

    @Schema(description = "工单状态：0 已取消 1 待派单 2 待接收 3 服务中 4 已完成 5 已关单；不传表示全部",
            example = "1")
    private Integer status;

}
