/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 售后工单统计
 *
 * 只统计「还在处理链路上」的四个状态 + 总量 + 今日新增。
 * 已取消不计入 pending/accepted/inService/finished，但计入 total ——
 * 不然「今天新报 10 单，处理完 8 单」会被取消单搅乱。
 */
@Schema(description = "管理后台 - 售后工单统计 Response VO")
@Data
public class AftersaleStatRespVO {

    @Schema(description = "待派单数量")
    private Long pending;
    @Schema(description = "待接收数量")
    private Long accepted;
    @Schema(description = "服务中数量")
    private Long inService;
    @Schema(description = "已完成数量")
    private Long finished;
    @Schema(description = "工单总数（不含已删除，含已取消）")
    private Long total;
    @Schema(description = "今日新增")
    private Long todayNew;

}
