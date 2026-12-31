/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 算价预览 Response VO
 *
 * 不落库，供前端拖动折扣时实时看金额。
 * 有这一层，前端不用自己算一遍价格规则（也就不会算出和后端不一致的数）。
 */
@Schema(description = "管理后台 - 方案算价预览 Response VO")
@Data
public class PlanPreviewRespVO {

    @Schema(description = "折扣率")
    private BigDecimal discount;
    @Schema(description = "折前总额（产品市场价合计）")
    private BigDecimal totalAmount;
    @Schema(description = "产品折后合计")
    private BigDecimal productAmount;
    @Schema(description = "附加费合计（安装 + 调试）")
    private BigDecimal surchargeAmount;

    /**
     * 附加费里的安装费分项。
     *
     * <p>为什么单独给：客户最常问的一句是「安装费多少钱」。
     * 只给 surchargeAmount 总额的话，销售只能回答「含在总价里」，报价说不清。
     * 两项之和恒等于 surchargeAmount。
     */
    private BigDecimal installFee;

    /** 附加费里的调试费分项，与 installFee 同口径 */
    private BigDecimal debugFee;
    @Schema(description = "应付合计 = 产品折后 + 附加费")
    private BigDecimal finalAmount;
    @Schema(description = "优惠金额 = 折前 - 产品折后")
    private BigDecimal discountAmount;

    @Schema(description = "毛利率（%）；成本价未维护或实收为 0 时为空")
    private BigDecimal grossRate;

    @Schema(description = "配单配置里的最低毛利率（%）")
    private BigDecimal minGrossRate;

    @Schema(description = "是否触发毛利率预警：true 表示毛利率低于最低毛利率，仅提示、不阻断保存")
    private Boolean warn;

    @Schema(description = "预警文案")
    private String warnMessage;

    private List<PlanRespVO.ItemVO> items;
}
