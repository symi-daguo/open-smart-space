/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 采购合同新增 / 修改 Request VO
 *
 * 修改只允许在草稿阶段：合同一旦生效，金额与有效期就是对外承诺，
 * 改它必须走「金额变更」动作并留痕，不能靠一个通用 update 悄悄改掉。
 */
@Schema(description = "管理后台 - 采购合同新增/修改 Request VO")
@Data
public class PurchaseContractSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "归属门店/部门")
    private Long deptId;

    @Schema(description = "供应商编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择供应商")
    private Long supplierId;

    @Schema(description = "合同金额（额度上限）", requiredMode = Schema.RequiredMode.REQUIRED, example = "500000.00")
    @NotNull(message = "请填写合同金额")
    private BigDecimal amount;

    @Schema(description = "签订日期")
    private LocalDate signDate;

    @Schema(description = "有效期-起")
    private LocalDate validFrom;

    @Schema(description = "有效期-止")
    private LocalDate validTo;

    @Schema(description = "附件地址（合同扫描件 URL）")
    private String attachmentUrl;

    @Schema(description = "备注")
    private String remark;

}
