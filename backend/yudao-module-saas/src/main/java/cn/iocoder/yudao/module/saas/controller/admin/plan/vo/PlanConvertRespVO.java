/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 一键下单结果 VO
 *
 * 返回「单号」而不是只返回 id：下单成功的下一步永远是「去看看这张单」，
 * 让前端为了显示一个单号再请求一次详情，是纯粹的多一次往返。
 */
@Schema(description = "管理后台 - 方案一键下单结果 VO")
@Data
public class PlanConvertRespVO {

    /** SALE_ORDER / PROJECT_OUT，前端据此决定跳哪个页面 */
    @Schema(description = "单据类型", example = "SALE_ORDER")
    private String orderType;

    @Schema(description = "单据类型文案", example = "销售单")
    private String orderLabel;

    @Schema(description = "单据 id")
    private Long orderId;

    @Schema(description = "单据编号", example = "XS202610290003")
    private String orderNo;

    @Schema(description = "明细行数")
    private Integer itemCount;

    @Schema(description = "数量合计")
    private Integer totalQty;

    /**
     * 金额：销售单是实收，项目出货单是 null（那张单只算成本，成本在出货那一刻才落定）
     */
    @Schema(description = "金额（项目出货单为 null）")
    private BigDecimal totalAmount;

    /** 方案号，回显用（「方案 FAxxx 已生成 XSxxx」） */
    @Schema(description = "来源方案编号")
    private String planNo;

}
