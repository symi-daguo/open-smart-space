/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.aiservice.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 与 A 侧（智能家居 AI 工作台）的对接配置（v1.2.0 B-1）。
 *
 * <p>对应环境变量：{@code AISERVICE_BASE_URL}、{@code AISERVICE_API_KEY}、{@code AISERVICE_WEB_BASE_URL}。
 * 默认关闭：未同时配置 {@code base-url} 与 {@code api-key} 时，方案页不显示「AI 生成」入口，
 * 状态接口返回 {@code enabled=false}，其余方案功能行为不变。
 *
 * <p>只通过 HTTP 调用 A 的公开 API（{@code orders/intake} → {@code orders/{id}/draft-plan}），
 * 不写回 A 的数据库，不做双向同步。
 */
@Data
@Component
@ConfigurationProperties(prefix = "aiservice")
public class AiServiceProperties {

    /** 总开关（默认开启，但只有配齐 base-url 与 api-key 才视为可用） */
    private Boolean enabled = true;

    /** A 侧 API 基地址，例如 http://127.0.0.1:3080 */
    private String baseUrl;

    /** A 侧服务账号 API Key（Authorization: Bearer），不写死、不落日志 */
    private String apiKey;

    /** A 侧 Web 地址，用于拼接「在 A 中查看方案」链接；留空时不返回跳转链接 */
    private String webBaseUrl;

    /** HTTP 超时秒数。A 侧草稿生成会调大模型，默认给 60 秒 */
    private Integer timeoutSeconds = 60;

    /** 是否已配置可用：总开关打开且 base-url / api-key 均非空 */
    public boolean isConfigured() {
        return Boolean.TRUE.equals(enabled) && notBlank(baseUrl) && notBlank(apiKey);
    }

    /** 规范化后的 API 基地址（去掉尾部斜杠）；未配置返回 null */
    public String normalizedBaseUrl() {
        return trimTrailingSlash(baseUrl);
    }

    /** 规范化后的 Web 基地址（去掉尾部斜杠）；未配置返回 null */
    public String normalizedWebBaseUrl() {
        return trimTrailingSlash(webBaseUrl);
    }

    private static String trimTrailingSlash(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String v = url.trim();
        while (v.endsWith("/")) {
            v = v.substring(0, v.length() - 1);
        }
        return v.isEmpty() ? null : v;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
