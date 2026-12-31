/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 应收台账 Response VO")
@Data
public class ReceivablePlanRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "关联客户编号")
    private Long customerId;

    @Schema(description = "关联项目编号")
    private Long projectId;

    @Schema(description = "关联合同编号")
    private Long contractId;

    @Schema(description = "收款节点：deposit / progress / final / other")
    private String stage;

    @Schema(description = "应收节点名称")
    private String planName;

    @Schema(description = "应收金额")
    private BigDecimal amount;

    @Schema(description = "已收金额")
    private BigDecimal receivedAmount;

    @Schema(description = "应收日期")
    private LocalDate dueDate;

    @Schema(description = "最近收款时间")
    private LocalDateTime receiveTime;

    @Schema(description = "状态：1 待收 2 部分收款 3 已收清 4 已取消")
    private Integer status;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "未收余额（应收 - 已收）")
    private BigDecimal outstanding;

    @Schema(description = "是否逾期（未收清且应收日期早于今天）")
    private Boolean overdue;

    @Schema(description = "逾期天数；未逾期为 0")
    private Integer overdueDays;

    @Schema(description = "账龄桶：未到期 / 1-30天 / 31-60天 / 61-90天 / 90天以上 / 已结清 / 已取消")
    private String agingBucket;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
