/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.wxpay;

import cn.hutool.core.util.StrUtil;
import tools.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import jakarta.annotation.Resource;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 微信支付 v3 客户端（JSAPI）
 *
 * <p><b>为什么自己写而不是引 weixin-java-pay</b>：本项目是 Spring Boot 4 + JDK 25，
 * 那个 SDK 的目标栈是 Boot 2.x + JDK 8，引进来会拉一串旧依赖。v3 的接口很少（JSAPI 下单、
 * 查单、关单、回调验签），用 JDK 自带 HttpClient + SHA256withRSA 就够，反而更可控。
 *
 * <p><b>本次不做真机验证</b>：所有方法在 {@link WxPayProperties#isReady()} 为 false 时
 * 会抛带明确原因的异常，不会静默失败，也不会因为缺配置而空指针。
 *
 * <p>v3 签名算法（官方要求，写死在这里避免抄错）：
 * <pre>
 * 待签名串 = 方法 + "\n" + URL路径(含query) + "\n" + 时间戳 + "\n" + 随机串 + "\n" + 请求体 + "\n"
 * 签名 = Base64(SHA256withRSA(待签名串, 商户私钥))
 * Authorization: WECHATPAY2-SHA256-RSA2048 mchid="..",nonce_str="..",signature="..",timestamp="..",serial_no=".."
 * </pre>
 */
@Component
@Slf4j
public class WxPayClient {

    private static final String HOST = "https://api.mch.weixin.qq.com";
    private static final String SCHEMA = "WECHATPAY2-SHA256-RSA2048";

    @Resource
    private WxPayProperties properties;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    /** 私钥读一次就缓存：每次下单都读文件会拖慢，而且文件句柄容易泄漏 */
    private volatile PrivateKey cachedPrivateKey;
    private volatile PublicKey cachedPlatformKey;

    /**
     * JSAPI 下单，返回 prepay_id
     *
     * @param orderNo  商户订单号
     * @param subject  商品描述（微信账单显示这句，限 127 字符）
     * @param amountFen 金额，**单位分**
     * @param openid   付款人 openid
     */
    public String jsapiPrepay(String orderNo, String subject, long amountFen, String openid) {
        ensureReady();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appid", properties.getAppId());
        body.put("mchid", properties.getMchId());
        body.put("description", StrUtil.maxLength(subject, 120));
        body.put("out_trade_no", orderNo);
        body.put("notify_url", properties.getNotifyUrl());
        Map<String, Object> amount = new LinkedHashMap<>();
        amount.put("total", amountFen);
        amount.put("currency", "CNY");
        body.put("amount", amount);
        Map<String, Object> payer = new LinkedHashMap<>();
        payer.put("openid", openid);
        body.put("payer", payer);

        String resp = post("/v3/pay/transactions/jsapi", toJson(body));
        String prepayId = readJson(resp).path("prepay_id").asText();
        if (StrUtil.isBlank(prepayId)) {
            throw new IllegalStateException("微信未返回 prepay_id：" + StrUtil.maxLength(resp, 300));
        }
        return prepayId;
    }

    /**
     * 生成小程序/H5 调起支付所需的参数
     *
     * <p>paySign 的待签名串与下单时不同，是 5 行：appId / timeStamp / nonceStr / package / 换行。
     */
    public Map<String, String> buildJsapiPayParams(String prepayId) {
        ensureReady();
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000);
        String nonceStr = UUID.randomUUID().toString().replace("-", "");
        String pkg = "prepay_id=" + prepayId;
        String message = properties.getAppId() + "\n" + timestamp + "\n" + nonceStr + "\n" + pkg + "\n";

        Map<String, String> params = new LinkedHashMap<>();
        params.put("appId", properties.getAppId());
        params.put("timeStamp", timestamp);
        params.put("nonceStr", nonceStr);
        params.put("package", pkg);
        params.put("signType", "RSA");
        params.put("paySign", sign(message));
        return params;
    }

    /** 查单（对账 / 前端轮询兜底用） */
    public String queryByOrderNo(String orderNo) {
        ensureReady();
        return get("/v3/pay/transactions/out-trade-no/" + orderNo + "?mchid=" + properties.getMchId());
    }

    /** 关单 */
    public void closeOrder(String orderNo) {
        ensureReady();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mchid", properties.getMchId());
        post("/v3/pay/transactions/out-trade-no/" + orderNo + "/close", toJson(body));
    }

    /**
     * 回调验签
     *
     * <p>微信 v3 回调带 4 个头：Wechatpay-Timestamp / Nonce / Signature / Serial。
     * 待验串 = 时间戳 + "\n" + 随机串 + "\n" + 报文 + "\n"，用平台公钥验 SHA256withRSA。
     *
     * <p><b>没配平台公钥时返回 false 而不是 true</b> —— 回调是「给钱就发货」的入口，
     * 验不了签名就必须拒绝，不能默认放行。
     */
    public boolean verifyNotify(String timestamp, String nonce, String body, String signature) {
        if (StrUtil.isBlank(properties.getPlatformPublicKeyPath())) {
            log.warn("[verifyNotify][未配置平台公钥，拒绝回调。生产环境必须配置 yudao.wxpay.platform-public-key-path]");
            return false;
        }
        try {
            String message = timestamp + "\n" + nonce + "\n" + body + "\n";
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(platformPublicKey());
            verifier.update(message.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (Exception e) {
            log.warn("[verifyNotify][验签异常] {}", e.getMessage());
            return false;
        }
    }

    // ==================== 内部 ====================

    private void ensureReady() {
        if (!properties.isReady()) {
            throw new IllegalStateException(
                    "微信支付未配置：请在 yudao.wxpay 下补齐 app-id / mch-id / serial-no / "
                            + "private-key-path / notify-url，并把 enabled 设为 true");
        }
    }

    private String post(String path, String body) {
        return request("POST", path, body);
    }

    private String get(String path) {
        return request("GET", path, "");
    }

    private String request(String method, String path, String body) {
        try {
            long ts = System.currentTimeMillis() / 1000;
            String nonce = UUID.randomUUID().toString().replace("-", "");
            String message = method + "\n" + path + "\n" + ts + "\n" + nonce + "\n" + body + "\n";
            String signature = sign(message);
            String authorization = SCHEMA + " mchid=\"" + properties.getMchId()
                    + "\",nonce_str=\"" + nonce + "\",signature=\"" + signature
                    + "\",timestamp=\"" + ts + "\",serial_no=\"" + properties.getSerialNo() + "\"";

            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(HOST + path))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", authorization)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json");
            if ("POST".equals(method)) {
                builder.POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            } else {
                builder.GET();
            }
            HttpResponse<String> resp = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() >= 300) {
                throw new IllegalStateException("微信接口返回 " + resp.statusCode() + "："
                        + StrUtil.maxLength(resp.body(), 300));
            }
            return resp.body();
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("调用微信支付失败：" + e.getMessage(), e);
        }
    }

    private String sign(String message) {
        try {
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(privateKey());
            signer.update(message.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signer.sign());
        } catch (Exception e) {
            throw new IllegalStateException("微信支付签名失败：" + e.getMessage(), e);
        }
    }

    private PrivateKey privateKey() {
        if (cachedPrivateKey == null) {
            synchronized (this) {
                if (cachedPrivateKey == null) {
                    cachedPrivateKey = loadPrivateKey(properties.getPrivateKeyPath());
                }
            }
        }
        return cachedPrivateKey;
    }

    private PublicKey platformPublicKey() {
        if (cachedPlatformKey == null) {
            synchronized (this) {
                if (cachedPlatformKey == null) {
                    cachedPlatformKey = loadPublicKey(properties.getPlatformPublicKeyPath());
                }
            }
        }
        return cachedPlatformKey;
    }

    private static PrivateKey loadPrivateKey(String path) {
        try {
            String pem = Files.readString(Path.of(path), StandardCharsets.UTF_8);
            String base64 = pem.replaceAll("-----BEGIN[^-]+-----", "")
                    .replaceAll("-----END[^-]+-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(base64);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException("读取商户私钥失败（" + path + "）：" + e.getMessage(), e);
        }
    }

    private static PublicKey loadPublicKey(String path) {
        try {
            String pem = Files.readString(Path.of(path), StandardCharsets.UTF_8);
            String base64 = pem.replaceAll("-----BEGIN[^-]+-----", "")
                    .replaceAll("-----END[^-]+-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(base64);
            return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException("读取平台公钥失败（" + path + "）：" + e.getMessage(), e);
        }
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            throw new IllegalStateException("序列化请求体失败：" + e.getMessage(), e);
        }
    }

    private JsonNode readJson(String s) {
        try {
            return objectMapper.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException("解析微信响应失败：" + e.getMessage(), e);
        }
    }
}
