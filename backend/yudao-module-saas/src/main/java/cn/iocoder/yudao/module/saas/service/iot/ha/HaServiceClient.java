/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot.ha;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import tools.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * HA 服务调用客户端
 *
 * 只做一件事：按 HA 的 REST 约定发一条 service 调用
 *   POST {baseUrl}/api/services/{domain}/{service}
 *   Authorization: Bearer {token}
 *   {"entity_id":"light.xxx", ...data 平铺}
 * 并把失败原因翻译成运维看得懂的中文（见 {@link #describeStatus}）。
 *
 * 关于超时：
 *   HA 是局域网设备，正常情况下 100~300ms 就返回；卡住通常是设备掉线或 HA 在等设备 ACK。
 *   所以单次读超时压到 15 秒以内，并且**不允许超过调用方给的剩余预算**
 *   （传进来的 budgetMs 是「整体 60 秒 deadline 还剩多少」），这样一个卡住的动作
 *   最多吃掉剩余时间，不会把整体拖爆。
 */
@Slf4j
@Component
public class HaServiceClient {

    /** 连接超时：局域网建连 5 秒还没成，基本就是这个地址不可达了 */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    /** 单次读超时上限，防止一次调用吃光整体预算 */
    private static final int MAX_READ_TIMEOUT_MS = 15_000;

    @Resource
    private RestTemplateBuilder restTemplateBuilder;

    @Resource
    private HaVirtualDeviceService virtualDeviceService;

    /**
     * 调用一个 HA service
     *
     * @param endpoint HA 连接信息
     * @param domain   域，如 light / cover / switch
     * @param service  服务，如 turn_on / set_cover_position
     * @param entityId 实体，如 light.ke_ting_zhu_deng
     * @param data     服务参数（可为 null），会与 entity_id 平铺成同一个对象
     * @param budgetMs 本次调用允许消耗的毫秒数（= 整体剩余预算）
     * @return 调用结果，不抛异常（异常已经翻译成 error 文案）
     */
    public HaCallResult callService(HaEndpoint endpoint, String domain, String service,
                                    String entityId, JsonNode data, int budgetMs) {
        /*
         * 虚拟实例：不走 HTTP，直接按 HA 语义把状态算出来写进设备表。
         *
         * 为什么放在这个唯一出口上：设备控制与场景下发都从这里出去，
         * 一处加分支就覆盖两条链路；分散到调用的地方改，必然漏掉一条。
         * 真实实例（http/https）完全不受影响。
         */
        if (virtualDeviceService.isVirtual(endpoint.baseUrl())) {
            // 把 instanceId 传下去：虚拟执行器写的是 iot_device，唯一口径是 (instance_id, entity_id)
            return virtualDeviceService.execute(domain, service, entityId, data, endpoint.instanceId());
        }

        String url = buildUrl(endpoint.baseUrl(), domain, service);
        String body = buildBody(entityId, data);

        // 每次调用按剩余预算构造 RestTemplate：超时必须是「这一条」的预算，
        // 用一个共享实例就没法按剩余时间收紧。
        int readTimeout = Math.max(1_000, Math.min(MAX_READ_TIMEOUT_MS, budgetMs));
        RestTemplate restTemplate = restTemplateBuilder
                .connectTimeout(CONNECT_TIMEOUT)
                .readTimeout(Duration.ofMillis(readTimeout))
                .build();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        // 明文长期令牌，只进请求头：本类任何一段日志都不得打印 headers 或 endpoint
        headers.set(HttpHeaders.AUTHORIZATION, "Bearer " + endpoint.token());

        try {
            ResponseEntity<String> response = restTemplate.postForEntity(
                    url, new HttpEntity<>(body, headers), String.class);
            int status = response.getStatusCode().value();
            if (status >= 200 && status < 300) {
                return HaCallResult.ok();
            }
            // 3xx 等非常规状态：HA 一般不会返回，保守当失败
            return HaCallResult.fail("HA 返回了非预期状态 " + status, status);
        } catch (HttpStatusCodeException e) {
            int status = e.getStatusCode().value();
            log.warn("[callService][{} {} 失败] status={} entityId={} body={}", domain, service, status, entityId,
                    brief(e.getResponseBodyAsString()));
            return HaCallResult.fail(describeStatus(status, e.getResponseBodyAsString()), status);
        } catch (ResourceAccessException e) {
            // 连接被拒 / DNS 解析失败 / 读超时，都走这里
            log.warn("[callService][{} {} 不可达] entityId={} err={}", domain, service, entityId, e.getMessage());
            return HaCallResult.fail("HA 不可达（连接超时或拒绝连接）：检查实例地址、HA 是否在线，"
                    + "以及本机到 HA 的网络：" + brief(e.getMessage()), 0);
        } catch (RestClientException e) {
            log.warn("[callService][{} {} 调用异常] entityId={}", domain, service, entityId, e);
            return HaCallResult.fail("调用 HA 出错：" + brief(e.getMessage()), 0);
        }
    }

    /**
     * 把 HTTP 状态码翻译成人话
     *
     * 这四种是现场最常见的问题，直接给出「下一步该去哪改」，
     * 比把 401/404 原样丢给业主有用得多。
     */
    private String describeStatus(int status, String responseBody) {
        String detail = StringUtils.hasText(responseBody) ? "（" + brief(responseBody) + "）" : "";
        if (status == 401) {
            return "令牌失效（401）：HA 长期访问令牌已过期或被撤销，请到「HA 实例」里重新生成并填写" + detail;
        }
        if (status == 403) {
            return "令牌无权限（403）：该令牌的用户没有调用此服务的权限" + detail;
        }
        if (status == 404) {
            return "实体或服务不存在（404）：检查 entity_id 是否拼错，或设备已从 HA 中删除" + detail;
        }
        if (status == 400) {
            return "HA 拒绝了参数（400）：service data 与该设备不匹配，例如亮度超出范围" + detail;
        }
        if (status >= 500) {
            return "HA 内部错误（" + status + "）：HA 本身或它背后的设备集成出问题了" + detail;
        }
        return "HA 返回 " + status + detail;
    }

    private String buildUrl(String baseUrl, String domain, String service) {
        String base = baseUrl;
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + "/api/services/" + domain + "/" + service;
    }

    /**
     * HA 的 body 形如 {"entity_id":"light.x","brightness":200}
     * —— data 是平铺进去的，不是嵌在 data 字段下（嵌进去 HA 会忽略参数，灯只开不带亮度）。
     */
    private String buildBody(String entityId, JsonNode data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("entity_id", entityId);
        if (data != null && data.isObject()) {
            data.properties().forEach(entry -> body.put(entry.getKey(), entry.getValue()));
        }
        return JsonUtils.toJsonString(body);
    }

    /** 截断日志/提示里的响应体，避免一屏全是 HTML 错误页 */
    private String brief(String text) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= 200 ? oneLine : oneLine.substring(0, 200) + "...";
    }

    /** 单条动作的调用结果 */
    @Data
    public static class HaCallResult {

        private boolean success;
        private String error;
        private int httpStatus;

        public static HaCallResult ok() {
            HaCallResult result = new HaCallResult();
            result.setSuccess(true);
            // 显式写 200：int 默认值是 0，而 0 在 fail() 里表示「连接没建立」。
            // 不写的话成功和连接失败在响应上都是 httpStatus=0，排查时分不清是哪种。
            result.setHttpStatus(200);
            return result;
        }

        public static HaCallResult fail(String error, int httpStatus) {
            HaCallResult result = new HaCallResult();
            result.setSuccess(false);
            result.setError(error);
            result.setHttpStatus(httpStatus);
            return result;
        }
    }

}
