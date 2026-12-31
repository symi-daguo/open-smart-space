/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 方案材料小计 Response VO
 *
 * 单独一个接口而不是把材料金额并进方案详情，是因为口径不同：
 *   plan_main.final_amount = 产品折后 + 安装调试费（已经被下单 / 合同 / 应收引用）
 *   材料小计             = 辅材另算（报价单上通常单列一段「辅材费」）
 * 合并进去会连带改掉成本核算、下单、合同的金额口径，风险远大于收益。
 */
@Schema(description = "管理后台 - 方案材料小计 Response VO")
@Data
public class PlanMaterialSummaryRespVO {

    @Schema(description = "方案编号")
    private Long planId;

    @Schema(description = "材料行数")
    private Integer itemCount;

    @Schema(description = "材料合计数量（不同单位的数量相加只作参考，不要当物理量用）")
    private BigDecimal totalQuantity;

    @Schema(description = "材料小计金额")
    private BigDecimal totalAmount;

    @Schema(description = "材料成本小计（按材料库当前成本价重算，供毛利参考）")
    private BigDecimal totalCost;
}
