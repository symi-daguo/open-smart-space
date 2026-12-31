/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 渠道转化统计 Response VO（「渠道客户」页上方卡片）
 *
 * 三个指标的口径（写在字段注释里，别只写在报表说明里）：
 *   customerCount 该渠道下的客户总数（crm_customer.channel_id = 本渠道，未删除）
 *   dealCount     其中 status = 3（签约客户）的数量
 *   dealAmount    签约客户名下方案的最终金额之和（plan_main.final_amount）
 *   conversionRate = dealCount / customerCount，0~1 之间的小数，
 *                  后端算而不是让前端除：0 分母的处理只该有一处。
 *
 * 为什么成交金额取方案金额而不是合同金额：
 *   本项目没有「合同金额」实体（prj_project 只有 contract_id，没有金额列），
 *   方案（plan_main.final_amount）是唯一落在客户维度上的可加金额。
 *   这对「哪个渠道的客户更值钱」这个问题的排序结论是成立的。
 */
@Schema(description = "管理后台 - 渠道转化统计 Response VO")
@Data
public class CustomerChannelStatRespVO {

    @Schema(description = "渠道编号")
    private Long channelId;

    @Schema(description = "渠道名称", example = "小区地推")
    private String channelName;

    @Schema(description = "渠道编码")
    private String channelCode;

    @Schema(description = "是否启用：1 启用 0 停用")
    private Integer enabled;

    @Schema(description = "客户总数")
    private Long customerCount;

    @Schema(description = "签约客户数（status = 3）")
    private Long dealCount;

    @Schema(description = "成交金额（签约客户名下方案金额之和）")
    private BigDecimal dealAmount;

    @Schema(description = "转化率：dealCount / customerCount，0~1")
    private BigDecimal conversionRate;
}
