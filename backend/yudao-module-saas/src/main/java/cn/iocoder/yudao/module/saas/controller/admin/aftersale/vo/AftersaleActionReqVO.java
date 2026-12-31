/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 工单状态动作 Request VO
 *
 * 派单 / 接单 / 到达 / 完成 / 关单 / 退回 / 取消 共用一个结构：
 * 这些动作都是「对某张工单做一件事」，字段按动作取用（派单看 assignUserId，完成看 solution*）。
 * 分成 7 个 VO 只会让 Controller 变成 7 个几乎一样的壳子。
 *
 * 必填项不在这里用 @NotNull 标注，而是由 Service 按动作校验 ——
 * 同一个字段在「接单」时不该填，在「派单」时必须填，注解没法表达这种条件必填。
 */
@Schema(description = "管理后台 - 售后工单动作 Request VO")
@Data
public class AftersaleActionReqVO {

    @Schema(description = "工单编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "工单编号不能为空")
    private Long id;

    @Schema(description = "派单：处理人编号")
    private Long assignUserId;

    @Schema(description = "完成：解决方式编号")
    private Long solutionId;

    @Schema(description = "完成：处理说明")
    private String solutionDesc;

    @Schema(description = "完成：本次成本（材料 + 人工）")
    private BigDecimal costAmount;

    @Schema(description = "完成：向客户收取的费用，保修为 0")
    private BigDecimal feeAmount;

    @Schema(description = "退回 / 取消：原因")
    private String remark;

}
