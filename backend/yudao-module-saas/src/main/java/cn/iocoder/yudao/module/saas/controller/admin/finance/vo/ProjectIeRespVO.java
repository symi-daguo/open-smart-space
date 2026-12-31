/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 项目收支 - 汇总表的一行
 *
 * 金额一律 BigDecimal：库是 numeric(14,2)，用 double 对账时会「少一分钱」，查不出来源。
 */
@Schema(description = "管理后台 - 项目收支行 Response VO")
@Data
public class ProjectIeRespVO {

    @Schema(description = "项目编号", example = "1800000000000000001")
    private Long projectId;

    @Schema(description = "项目名称", example = "大锅小区 3-1801 全屋智能")
    private String projectName;

    @Schema(description = "项目编号（业务单号，如 XM202610280001）", example = "XM202610280001")
    private String projectNo;

    /** 1 待开工 2 施工中 3 已完成 4 已作废 */
    @Schema(description = "项目状态：1 待开工 2 施工中 3 已完成 4 已作废", example = "2")
    private Integer projectStatus;

    @Schema(description = "客户编号", example = "1800000000000000002")
    private Long customerId;

    @Schema(description = "客户名称（姓名为空时退回公司主体）", example = "张伟")
    private String customerName;

    @Schema(description = "联系电话", example = "13800138000")
    private String customerPhone;

    @Schema(description = "业务员用户编号", example = "1024")
    private Long ownerUserId;

    @Schema(description = "业务员姓名", example = "李销售")
    private String ownerUserName;

    @Schema(description = "签约时间（prj_project.sign_time；未签约为空）", example = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime signTime;

    /** 合同总金额：项目关联方案的折后总额，只算方案状态 >= 3（已签约及以后） */
    @Schema(description = "合同总金额", example = "128000.00")
    private BigDecimal contractAmount;

    /** 业务回款：该项目下 fin_voucher 中 biz_type = 1 且未冲正的金额合计 */
    @Schema(description = "业务回款", example = "64000.00")
    private BigDecimal receivedAmount;

    /** 未回款 = 合同额 - 已回款；合同额为 0（方案未签约）时为 null，不返回一个假负数 */
    @Schema(description = "未回款金额", example = "64000.00")
    private BigDecimal unreceivedAmount;

    /** 回款率（百分比，保留一位小数）；合同额为 0 时为 null，不返回 0 也不抛除零异常 */
    @Schema(description = "回款率（%）", example = "50.0")
    private BigDecimal receiveRate;
}
