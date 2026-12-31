/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.aiservice.core;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.framework.aiservice.config.AiServiceProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A 侧（智能家居 AI 工作台）HTTP 客户端（v1.2.0 B-1）。
 *
 * <p>接口契约（见仓库根目录外部的双产品线协作总纲 §5.2，仅传 ID 与展示所需摘要）：
 * <ul>
 *   <li>{@code POST /api/orders/intake}：{ rawInput, clientRequestId, source, sourceRef }，
 *       带 {@code source} 时自动建档并返回 {@code orderId}；</li>
 *   <li>{@code POST /api/orders/{orderId}/draft-plan}：需求单 → DRAFT 方案草稿，返回
 *       {@code { orderId, planId, status, deduped }}；</li>
 *   <li>{@code GET /api/plans/{planId}}：读取方案详情，尽力提取封面图链接。</li>
 * </ul>
 *
 * <p>HTTP 用 JDK 内置 {@link HttpClient}（零新增依赖），认证头 {@code Authorization: Bearer <apiKey>}。
 * 不记录 API Key 与客户原文，不把上游错误响应全文抛给前端。
 */
@Slf4j
@Component
public class AiServiceClient {

    /** intake 请求的来源标识：B 侧开放智能空间平台 */
    public static final String SOURCE = "oss";

    private final AiServiceProperties props;
    private final HttpClient http;

    public AiServiceClient(AiServiceProperties props) {
        this.props = props;
        int timeout = props.getTimeoutSeconds() == null || props.getTimeoutSeconds() <= 0
                ? 60 : props.getTimeoutSeconds();
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.min(timeout, 15)))
                .build();
    }

    /** A 侧 draft-plan 返回摘要 */
    public record DraftPlanResult(String orderId, String planId, String status, boolean deduped) {}

    /**
     * 客户需求入站（自动建档）。返回 A 侧订单 id；A 要求 rawInput 10–4000 字。
     */
    public String intake(String rawInput, String clientRequestId, String sourceRef) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("rawInput", rawInput);
        body.put("clientRequestId", clientRequestId);
        body.put("source", SOURCE);
        body.put("sourceRef", sourceRef);
        JsonNode json = postJson("/api/orders/intake", body, clientRequestId);
        String orderId = text(json, "orderId");
        if (orderId == null) {
            throw new AiServiceException("上游未返回 orderId");
        }
        return orderId;
    }

    /**
     * 需求单 → 方案草稿（可重复调用；已存在直接返回既有 planId）。
     */
    public DraftPlanResult draftPlan(String orderId) {
        JsonNode json = postJson("/api/orders/" + encode(orderId) + "/draft-plan", null, null);
        String planId = text(json, "planId");
        String status = text(json, "status");
        boolean deduped = json != null && json.path("deduped").asBoolean(false);
        return new DraftPlanResult(orderId, planId, status == null ? "unknown" : status, deduped);
    }

    /**
     * 尽力读取 A 方案封面图链接：先看顶层 {@code coverUrl}，再看封面页的常见图片字段。
     * 读取失败或没有封面字段都返回 {@code null}，不阻断主流程。
     */
    public String fetchCoverUrl(String planId) {
        if (planId == null || planId.isBlank()) {
            return null;
        }
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(props.normalizedBaseUrl() + "/api/plans/" + encode(planId)))
                    .timeout(timeout())
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + props.getApiKey())
                    .GET()
                    .build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return null;
            }
            return extractCoverUrl(JsonUtils.parseTree(resp.body()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.debug("[aiservice] 读取方案封面失败：{}", e.getMessage());
            return null;
        }
    }

    /**
     * 从 A 侧方案详情 JSON 提取封面图链接（纯函数，可单测）。
     */
    public static String extractCoverUrl(JsonNode root) {
        if (root == null) {
            return null;
        }
        String direct = text(root, "coverUrl");
        if (direct != null) {
            return limit(direct, 1024);
        }
        JsonNode pages = root.get("pages");
        if (pages != null && pages.isArray()) {
            for (JsonNode page : pages) {
                if (!"cover".equals(text(page, "type"))) {
                    continue;
                }
                for (String key : new String[]{"imageUrl", "coverUrl", "renderUrl", "image"}) {
                    String url = text(page, key);
                    if (url != null) {
                        return limit(url, 1024);
                    }
                }
            }
        }
        return null;
    }

    private JsonNode postJson(String path, Object body, String idempotencyKey) {
        if (!props.isConfigured()) {
            throw new IllegalStateException("A 侧 AI 服务未配置：检查 aiservice.base-url / api-key");
        }
        String url = props.normalizedBaseUrl() + path;
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(timeout())
                    .header("Content-Type", "application/json;charset=UTF-8")
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + props.getApiKey());
            if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                builder.header("X-Idempotency-Key", idempotencyKey);
            }
            if (body == null) {
                builder.POST(HttpRequest.BodyPublishers.noBody());
            } else {
                builder.POST(HttpRequest.BodyPublishers.ofString(
                        JsonUtils.toJsonString(body), StandardCharsets.UTF_8));
            }
            HttpResponse<String> resp = http.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode json = parseQuietly(resp.body());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new AiServiceException("HTTP " + resp.statusCode() + errorSuffix(json));
            }
            if (json == null) {
                throw new AiServiceException("上游返回不是合法 JSON");
            }
            return json;
        } catch (AiServiceException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiServiceException("请求被中断");
        } catch (Exception e) {
            log.warn("[aiservice] POST {} 失败：{}", path, e.getClass().getSimpleName());
            throw new AiServiceException("网络或超时：" + e.getClass().getSimpleName());
        }
    }

    private Duration timeout() {
        int timeout = props.getTimeoutSeconds() == null || props.getTimeoutSeconds() <= 0
                ? 60 : props.getTimeoutSeconds();
        return Duration.ofSeconds(timeout);
    }

    private static JsonNode parseQuietly(String body) {
        try {
            return JsonUtils.parseTree(body);
        } catch (Exception e) {
            return null;
        }
    }

    /** 只取上游错误体里的短提示（message / msg），避免把整段响应透传出去 */
    private static String errorSuffix(JsonNode json) {
        if (json == null) {
            return "";
        }
        String msg = text(json, "message");
        if (msg == null) {
            msg = text(json, "msg");
        }
        return msg == null ? "" : "：" + limit(msg, 200);
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode v = node.get(field);
        if (v == null || v.isNull()) {
            return null;
        }
        String s = v.asText();
        return s == null || s.isBlank() ? null : s;
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String limit(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
