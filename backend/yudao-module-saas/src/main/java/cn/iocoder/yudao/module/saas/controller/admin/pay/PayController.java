/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.pay;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.saas.controller.admin.pay.vo.PayVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.pay.PayOrderDO;
import cn.iocoder.yudao.module.saas.service.pay.PayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 微信支付
 *
 * <p>H5/小程序侧（create / query / my-orders）与微信回调（notify）都是匿名接口；
 * 回调的信任靠**签名验签**，不靠登录态。
 *
 * <p><b>本模块只准备接口，不做真机验证</b>。未配置商户号时 create 会返回明确提示。
 */
@Tag(name = "管理后台 - 微信支付")
@RestController
@RequestMapping("/saas/pay")
@Validated
public class PayController {

    @Resource
    private PayService payService;

    @PostMapping("/create")
    @Operation(summary = "下单（H5/小程序）", description = "先落库再调微信；未配置商户号时给出明确提示")
    @PermitAll
    @TenantIgnore
    public CommonResult<PayVO.CreateResp> create(@Valid @RequestBody PayVO.CreateReq reqVO) {
        return success(payService.createOrder(reqVO));
    }

    @PostMapping("/notify")
    @Operation(summary = "微信支付回调", description = "验签 + 幂等更新；返回 SUCCESS 微信才停止重试")
    @PermitAll
    @TenantIgnore
    public String notify(@RequestHeader(value = "Wechatpay-Timestamp", required = false) String timestamp,
                         @RequestHeader(value = "Wechatpay-Nonce", required = false) String nonce,
                         @RequestHeader(value = "Wechatpay-Signature", required = false) String signature,
                         @RequestBody String body) {
        // 微信要求返回裸 JSON（不是 CommonResult），否则会一直重试
        return payService.handleNotify(timestamp, nonce, body, signature);
    }

    @GetMapping("/query")
    @Operation(summary = "按订单号查询")
    @PermitAll
    @TenantIgnore
    public CommonResult<PayOrderDO> query(@RequestParam("orderNo") String orderNo) {
        return success(payService.query(orderNo));
    }

    @GetMapping("/my-orders")
    @Operation(summary = "我的订单（按 openid）")
    @PermitAll
    @TenantIgnore
    public CommonResult<List<PayOrderDO>> myOrders(@RequestParam("openid") String openid,
                                                  @RequestParam(value = "limit", defaultValue = "20") Integer limit) {
        return success(payService.getMyOrders(openid, limit == null ? 20 : limit));
    }

    @PutMapping("/close")
    @Operation(summary = "关闭订单")
    @PreAuthorize("@ss.hasPermission('saas:mkt:pay:manage')")
    public CommonResult<Boolean> close(@RequestParam("orderNo") String orderNo) {
        payService.close(orderNo);
        return success(true);
    }
}
