/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 合同对账：这份合同收了多少、还差多少
 *
 * 金额口径：
 *   contractAmount  合同金额快照（ele_contract.contract_amount）
 *   receivedAmount  该合同下 fin_voucher 中 biz_type = 1 且未冲正的金额合计
 *   unreceived      合同金额 - 已收；合同金额为空时返回 null，不返回假负数
 */
@Schema(description = "管理后台 - 合同收款汇总 Response VO")
@Data
public class ContractPaymentRespVO {

    @Schema(description = "合同编号", example = "1800000000000000001")
    private Long contractId;

    @Schema(description = "合同单号", example = "HT202612020001")
    private String contractNo;

    @Schema(description = "合同金额（快照）", example = "128000.00")
    private BigDecimal contractAmount;

    @Schema(description = "已收金额", example = "64000.00")
    private BigDecimal receivedAmount;

    @Schema(description = "未收金额；合同金额为空时为 null", example = "64000.00")
    private BigDecimal unreceivedAmount;
}
