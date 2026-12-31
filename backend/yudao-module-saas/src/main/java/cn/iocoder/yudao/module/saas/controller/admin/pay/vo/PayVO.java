/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.pay.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 支付相关 VO
 */
public class PayVO {

    @Schema(description = "下单请求（H5 / 小程序）")
    @Data
    public static class CreateReq {
        @NotNull(message = "租户不能为空")
        private Long tenantId;
        /** 1 课程报名 2 活动门票 3 商品 9 其它 */
        private Integer bizType;
        private String bizRef;
        @NotEmpty(message = "商品描述不能为空")
        private String subject;
        @Schema(description = "金额，单位分", example = "9900")
        @NotNull(message = "金额不能为空")
        @Min(value = 1, message = "金额至少 1 分")
        private Long amount;
        @NotEmpty(message = "openid 不能为空")
        private String openid;
        private String remark;
    }

    @Schema(description = "下单结果")
    @Data
    public static class CreateResp {
        private String orderNo;
        /** 微信 prepay_id */
        private String prepayId;
        /** 前端调起支付用的参数（appId/timeStamp/nonceStr/package/signType/paySign） */
        private java.util.Map<String, String> payParams;
        private Long amount;
    }
}
