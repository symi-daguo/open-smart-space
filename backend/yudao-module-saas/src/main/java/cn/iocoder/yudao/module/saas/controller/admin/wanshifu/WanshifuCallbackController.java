/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.wanshifu;

import cn.iocoder.yudao.module.saas.framework.wanshifu.core.bo.WanshifuCallbackResp;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import jakarta.annotation.security.PermitAll;
import cn.iocoder.yudao.module.saas.service.wanshifu.WanshifuCallbackService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


/**
 * 万师傅开放平台回调接收。
 *
 * <p><b>为什么是 {@code @PermitAll}</b>：调用方是万师傅的服务器，没有后台登录态。
 * 鉴权靠两件事：一是 URL 不可猜（不在任何菜单里暴露），二是报文签名校验。
 * 和 AgentGatewayController / ScreenPublicController 是同一套思路——
 * 明确只放行这两个入口，不要为了省事把整个模块放开。
 *
 * <p><b>为什么可以用 {@code @TenantIgnore}</b>：万师傅不带 tenant-id 头，租户拦截器会在进 Controller 前就报
 * "请求的租户标识未传递"。这里忽略租户是安全的——回调只写自己那张不继承 TenantBaseDO 的日志表
 * （tenant_id 固定 0），不查也不改任何业务表，不存在跨租户串数据的风险。
 *
 * <p><b>为什么入参是 String 而不是 DTO</b>：
 * <ol>
 *   <li>要验签就必须用<b>原始字节</b>——先反序列化再序列化，字段顺序和空格会变，签名必错；</li>
 *   <li>回调字段名不统一（不同节点不一样），用 DTO 会因未知字段报错或丢数据。</li>
 * </ol>
 *
 * <p><b>为什么必须返回 200</b>：万师傅收不到 200 会按它的策略不断重推。
 * 哪怕我们内部解析失败，也要先把原文存下来再返回 200 —— 后续靠日志补处理，
 * 不能让重推把对方的重试队列打满。
 *
 * <p>回调地址（申请密钥时填这两个）：
 * <pre>
 * 下单结果回传：https://你的域名/admin-api/saas/integration/wanshifu/callback/order
 * 服务节点回传：https://你的域名/admin-api/saas/integration/wanshifu/callback/node
 * </pre>
 */
@Tag(name = "管理后台 - 万师傅回调")
@RestController
@PermitAll
@TenantIgnore
@RequestMapping("/saas/integration/wanshifu/callback")
@Slf4j
public class WanshifuCallbackController {

    @Resource
    private WanshifuCallbackService callbackService;

    /**
     * 下单结果通知的兼容入口。
     *
     * <p>按万师傅文档，下单结果其实走的是服务节点里的 {@code user_order_create}，
     * 也就是都从 {@code /node} 进来。保留这个入口是为了：
     * 申请密钥时对方要填两个地址，万一按旧版文档分开发，这里也不至于 404。
     */
    @PostMapping("/order")
    @Operation(summary = "下单结果回调（兼容入口）", description = "实际下单结果走 /node 的 user_order_create 节点")
    public WanshifuCallbackResp orderCallback(@RequestBody(required = false) String rawBody) {
        log.info("[wanshifu-callback] 收到下单结果回调（兼容入口），长度={}", rawBody == null ? 0 : rawBody.length());
        return callbackService.handleNode(rawBody);
    }

    @PostMapping("/node")
    @Operation(summary = "服务节点回调", description = "指派/预约/签到/完工/关闭等全部节点，含下单结果 user_order_create")
    public WanshifuCallbackResp nodeCallback(@RequestBody(required = false) String rawBody) {
        log.info("[wanshifu-callback] 收到节点回调，长度={}", rawBody == null ? 0 : rawBody.length());
        WanshifuCallbackResp resp = callbackService.handleNode(rawBody);
        log.info("[wanshifu-callback] 节点回调响应 retCode={} retMsg={}", resp.getRetCode(), resp.getRetMsg());
        return resp;
    }
}
