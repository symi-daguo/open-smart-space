/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Home Assistant HTTP 客户端
 *
 * 只做两件事：探活（GET /api/）和读版本（GET /api/config）。
 * 不引 WebClient/RestTemplate：这里是有超时上限的一次性短请求，
 * JDK 自带的 java.net.http.HttpClient 就够，还省掉一个连接池配置和一个依赖。
 *
 * 三个刻意的选择：
 *   1. **5 秒硬超时**（连接 + 读取各自 5 秒）。HA 在内网，5 秒连不上基本就是地址/端口错了，
 *      再等下去只会让「健康检查」按钮转圈转到用户以为页面卡死；
 *   2. **把失败分类**交给上层（返回 Kind 而不是抛异常）：连不上是预期内的业务结果，
 *      要写进 last_error 落库，抛异常会被事务回滚掉；
 *   3. **不解析 JSON**：/api/config 只取 version，一条正则比引 Jackson 更稳
 *      （Spring Boot 4 默认 Jackson 3，包名变了，少一个踩坑点）。
 */
@Component
@Slf4j
public class HaClient {

    /** 超时时间：连接 5 秒、读 5 秒，不做重试 */
    public static final Duration TIMEOUT = Duration.ofSeconds(5);

    private static final Pattern VERSION_PATTERN = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"");

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** 失败分类，由上层决定映射成 status=2 还是 3 */
    public enum Kind {
        /** 200 且响应体含 API running */
        SUCCESS,
        /** 网络层不通：超时、拒绝、域名解析失败 */
        UNREACHABLE,
        /** 401 / 403，服务通但令牌不对 */
        TOKEN_INVALID,
        /** 通了、但返回的不是 HA（比如连到了路由器管理页） */
        NOT_HA,
        /** 其它非 200 */
        HTTP_ERROR
    }

    @Getter
    public static class TestResult {

        private final Kind kind;
        /** 补充说明，用于给用户看的具体原因 */
        private final String detail;
        private final int httpStatus;
        private final String version;

        private TestResult(Kind kind, String detail, int httpStatus, String version) {
            this.kind = kind;
            this.detail = detail;
            this.httpStatus = httpStatus;
            this.version = version;
        }

        public boolean isSuccess() {
            return kind == Kind.SUCCESS;
        }
    }

    /**
     * 探活 + 取版本
     *
     * @param baseUrl 形如 http://192.0.2.10:8123（末尾斜杠可有可无）
     * @param token   长期访问令牌，可空（空则必然 401，这里照发，让 HA 自己回答）
     */
    public TestResult ping(String baseUrl, String token) {
        String root = trimSlash(baseUrl);
        HttpResponse<String> api;
        try {
            api = get(root + "/api/", token);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new TestResult(Kind.UNREACHABLE, "请求被中断", 0, null);
        } catch (Exception e) {
            return new TestResult(Kind.UNREACHABLE, describe(e), 0, null);
        }

        int code = api.statusCode();
        if (code == 401 || code == 403) {
            return new TestResult(Kind.TOKEN_INVALID, "HTTP " + code, code, null);
        }
        if (code != 200) {
            return new TestResult(Kind.HTTP_ERROR, "HTTP " + code, code, null);
        }
        // HA 的 /api/ 是纯文本 "API running."
        String body = api.body();
        if (body == null || !body.contains("API running")) {
            return new TestResult(Kind.NOT_HA, "响应体不是 API running", code, null);
        }
        return new TestResult(Kind.SUCCESS, null, code, fetchVersion(root, token));
    }

    // ==================== 内部方法 ====================

    private HttpResponse<String> get(String url, String token) throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("Accept", "application/json, text/plain, */*")
                .GET();
        if (token != null && !token.isBlank()) {
            builder.header("Authorization", "Bearer " + token);
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** 版本拿不到不算测试失败 —— 能连上就是能连上，版本只用于展示 */
    private String fetchVersion(String root, String token) {
        try {
            HttpResponse<String> resp = get(root + "/api/config", token);
            if (resp.statusCode() != 200 || resp.body() == null) {
                return null;
            }
            Matcher matcher = VERSION_PATTERN.matcher(resp.body());
            return matcher.find() ? matcher.group(1) : null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.debug("[fetchVersion][{} 读取版本失败：{}]", root, e.getMessage());
            return null;
        }
    }

    private static String describe(Exception e) {
        if (e instanceof HttpTimeoutException) {
            return "连接超时，5 秒内没有响应";
        }
        if (e instanceof ConnectException) {
            return "连接被拒绝，端口可能没开放";
        }
        if (e instanceof UnknownHostException) {
            return "域名解析失败";
        }
        if (e instanceof IllegalArgumentException) {
            return "地址格式不正确";
        }
        String msg = e.getMessage();
        return msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg;
    }

    private static String trimSlash(String url) {
        String s = url == null ? "" : url.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

}
