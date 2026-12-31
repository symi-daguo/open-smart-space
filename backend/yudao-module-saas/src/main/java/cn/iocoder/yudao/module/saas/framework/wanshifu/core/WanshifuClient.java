/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.wanshifu.core;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.framework.wanshifu.config.WanshifuProperties;
import cn.iocoder.yudao.module.saas.framework.wanshifu.core.bo.WanshifuOrderCreateBO;
import cn.iocoder.yudao.module.saas.util.wanshifu.WanshifuSignUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 万师傅开放平台 HTTP 客户端。
 *
 * <p>文档：<a href="https://wanshifu-open.apifox.cn/">万师傅开放平台文档中心</a>
 *
 * <p><b>为什么签名和发送必须用同一份 JSON 字符串</b>：
 * 万师傅的签名是对"业务 JSON 的 Base64"做 MD5。如果序列化两次（一次签名、一次发送），
 * 字段顺序或空格只要有差异，服务端算出来的签名就和我们对不上，会一直报签名错误且极难排查。
 * 所以这里先序列化一次成 {@code businessJson}，签名和请求体都复用它。
 *
 * <p>HTTP 用 JDK 内置 {@link HttpClient}（和同模块的 HaClient 保持一致，零额外依赖）。
 */
@Slf4j
@Component
public class WanshifuClient {

    private final WanshifuProperties props;
    private final HttpClient http;

    public WanshifuClient(WanshifuProperties props) {
        this.props = props;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(
                        props.getTimeoutSeconds() == null ? 15 : props.getTimeoutSeconds()))
                .build();
    }

    // ==================== 请求体构造（纯函数，可单测） ====================

    /**
     * 构造完整请求体：公共参数 + busData/checkData。
     *
     * <p>抽成独立方法是为了能单测——不需要真网络就能验证字段齐全、签名格式正确。
     *
     * @param businessJson 业务参数 JSON（调用方序列化好的，签名与发送共用这一份）
     * @return 可直接序列化为请求体的有序 Map
     */
    public Map<String, Object> buildRequestBody(String businessJson) {
        if (!props.isReady()) {
            throw new IllegalStateException(
                    "万师傅对接未配置：检查 wanshifu.enabled / license-id / company-secret / base-url");
        }
        // 复用签名工具生成 busData/checkData/licenseId/timestamp 四个公共字段
        Map<String, Object> body = new LinkedHashMap<>(
                WanshifuSignUtils.buildCommonParams(businessJson, props.getLicenseId(), props.getCompanySecret()));
        // childAccount 是可选子账号，没配就不传
        body.put("childAccount", "");
        return body;
    }

    // ==================== 发送 ====================

    /**
     * 发送业务请求。
     *
     * @param path         接口路径，如 {@code /order/closeOrder}
     * @param businessData 业务对象（会被序列化一次，签名与发送共用）
     * @return 万师傅返回的 JSON（含 retCode / retMsg / retData）
     * @throws WanshifuException 网络异常或 HTTP 非 200
     */
    public JsonNode post(String path, Object businessData) {
        // 只序列化这一次，后面签名和请求体都复用它
        String businessJson = JsonUtils.toJsonString(businessData);
        Map<String, Object> body = buildRequestBody(businessJson);
        String url = trimTrailingSlash(props.getBaseUrl()) + path;
        String requestBody = JsonUtils.toJsonString(body);

        log.info("[wanshifu] POST {}  licenseId={}  business={}", path, props.getLicenseId(), abbreviate(businessJson));
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(
                            props.getTimeoutSeconds() == null ? 15 : props.getTimeoutSeconds()))
                    .header("Content-Type", "application/json;charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                throw new WanshifuException("HTTP " + resp.statusCode() + "：" + abbreviate(resp.body()));
            }
            JsonNode json = JsonUtils.parseObject(resp.body(), JsonNode.class);
            log.info("[wanshifu] POST {}  retCode={}  retMsg={}", path,
                    json == null ? null : json.get("retCode"),
                    json == null ? null : json.get("retMsg"));
            return json;
        } catch (WanshifuException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WanshifuException("请求被中断：" + path, e);
        } catch (Exception e) {
            log.error("[wanshifu] POST {} 失败", path, e);
            throw new WanshifuException("请求失败：" + path + "，" + e.getMessage(), e);
        }
    }

    // ==================== 业务接口 ====================

    /**
     * 下单（支持批量）。
     *
     * <p>文档：{@code /order/batchCreateAsync}
     *
     * <p><b>注意这是异步接口</b>：返回 {@code retData=1} 只表示"订单接收成功"，
     * 不代表下单成功。真正的结果（含失败原因）通过下单结果回调通知，
     * 所以调用方必须把派工单状态置为"已提交待确认"，不能直接当作已派单。
     *
     * <p>busData 里是**数组**（即使只下一单也要包成 List）——这点和关单/查询不同。
     *
     * @param orders 下单请求列表
     */
    public JsonNode createOrder(List<WanshifuOrderCreateBO> orders) {
        if (orders == null || orders.isEmpty()) {
            throw new IllegalArgumentException("下单请求不能为空");
        }
        return post("/order/batchCreateAsync", orders);
    }

    /**
     * 关闭订单。
     *
     * <p>文档：{@code /order/closeOrder}；异步生效，结果由回调通知。
     *
     * <p>已知失败码（文档给）：801 已托管费用不可关、802 总包已报价不可关、
     * 803 已指派师傅无法关、804 非对接订单、805 无关单权限、806 非本账号订单。
     *
     * @param thirdOrderNo 我们的派工单号（对应万师傅的 thirdOrderNo）
     * @param reason       关单原因
     */
    public JsonNode closeOrder(String thirdOrderNo, String reason) {
        Map<String, Object> biz = new LinkedHashMap<>(2);
        biz.put("thirdOrderNo", thirdOrderNo);
        biz.put("reason", reason);
        return post("/order/closeOrder", biz);
    }

    /**
     * 查询订单费用明细。
     *
     * <p>文档：{@code /order/costDetail}。用于和本地人工费对账。
     *
     * @param orderNo 万师傅订单号（不是我们的派工单号）
     */
    public JsonNode queryCostDetail(String orderNo) {
        Map<String, Object> biz = new LinkedHashMap<>(1);
        biz.put("orderNo", orderNo);
        return post("/order/costDetail", biz);
    }

    /**
     * 查询师傅报价列表。
     *
     * <p>文档：{@code /order/masterOfferPriceList}。走"报价招标"模式时用来选师傅。
     *
     * @param orderNo 万师傅订单号
     */
    public JsonNode queryMasterOffers(String orderNo) {
        Map<String, Object> biz = new LinkedHashMap<>(1);
        biz.put("orderNo", orderNo);
        return post("/order/masterOfferPriceList", biz);
    }

    /**
     * 判断某次响应是否成功（万师傅用 retCode 字符串 "200" 表示成功）。
     */
    public static boolean isSuccess(JsonNode resp) {
        return resp != null && resp.has("retCode") && "200".equals(resp.get("retCode").asString());
    }

    // ==================== 小工具 ====================

    private static String trimTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String abbreviate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() <= 200 ? s : s.substring(0, 200) + "...";
    }

    /** 万师傅调用异常 */
    public static class WanshifuException extends RuntimeException {
        public WanshifuException(String message) {
            super(message);
        }

        public WanshifuException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
