/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.server.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * 接口文档 / 监控路径的应用层兜底保护。
 *
 * <p>生产环境关闭接口文档（{@code knife4j.enable=false}，或 {@code springdoc.api-docs.enabled=false} /
 * {@code springdoc.swagger-ui.enabled=false}）后，仅靠框架开关无法移除 Knife4j 静态 webjar 壳页面，
 * 且未映射路径会被全局异常处理器包装为 HTTP 200 + 业务码 404；因此由本过滤器在进入 Spring Security /
 * DispatcherServlet 之前直接返回真实 HTTP 404（含 Actuator 监控路径）。</p>
 *
 * <p>文档开启（默认本地/开发配置）时不拦截任何请求，不影响原有文档访问；业务接口
 * {@code /admin-api/**} 与前端静态资源不在拦截名单内。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class DocumentationExposureBlockFilter extends OncePerRequestFilter {

    /**
     * 需要保护的文档 / 监控根路径：精确匹配或其子路径匹配。
     */
    static final List<String> PROTECTED_ROOTS = List.of(
            "/doc.html",
            "/swagger-ui.html",
            "/swagger-ui",
            "/v3/api-docs",
            "/swagger-resources",
            "/webjars",
            "/druid",
            "/actuator"
    );

    private final boolean blockDocumentation;

    public DocumentationExposureBlockFilter(Environment environment) {
        this.blockDocumentation = isDocumentationDisabled(environment);
    }

    /**
     * 文档开关任一关闭即视为文档关闭（fail-closed）；未配置时按内置开发配置默认开启处理。
     */
    static boolean isDocumentationDisabled(Environment environment) {
        boolean knife4jEnabled = environment.getProperty("knife4j.enable", Boolean.class, true);
        boolean apiDocsEnabled = environment.getProperty("springdoc.api-docs.enabled", Boolean.class, true);
        boolean swaggerUiEnabled = environment.getProperty("springdoc.swagger-ui.enabled", Boolean.class, true);
        return !knife4jEnabled || !apiDocsEnabled || !swaggerUiEnabled;
    }

    static boolean isProtectedPath(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        for (String root : PROTECTED_ROOTS) {
            if (path.equals(root) || path.startsWith(root + "/")) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (blockDocumentation && isProtectedPath(resolvePath(request))) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        filterChain.doFilter(request, response);
    }

    /**
     * 解析并归一化请求路径：剥离上下文路径、多次百分号解码（封堵单/双重编码）、
     * 统一分隔符、移除矩阵参数与点段、合并重复斜杠并转小写后再匹配。
     */
    private static String resolvePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return null;
        }
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        // 最多解码 3 轮，覆盖 %76 / %2576 之类的单重与双重编码；正常路径一轮后即稳定
        for (int i = 0; i < 3; i++) {
            String decoded = decodePercent(uri);
            if (decoded.equals(uri)) {
                break;
            }
            uri = decoded;
        }
        uri = uri.replace('\\', '/');
        String[] segments = uri.split("/", -1);
        Deque<String> normalized = new ArrayDeque<>();
        for (String segment : segments) {
            int semicolon = segment.indexOf(';');
            if (semicolon >= 0) {
                segment = segment.substring(0, semicolon);
            }
            segment = stripControlChars(segment);
            if (segment.isEmpty() || ".".equals(segment)) {
                continue;
            }
            if ("..".equals(segment)) {
                if (!normalized.isEmpty()) {
                    normalized.removeLast();
                }
                continue;
            }
            normalized.addLast(segment);
        }
        String path = "/" + String.join("/", normalized);
        return path.toLowerCase(Locale.ROOT);
    }

    /**
     * 只解码合法的 %HH 序列；非法序列原样保留，避免畸形 URL 触发异常。
     */
    private static String decodePercent(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '%' && i + 2 < value.length()) {
                int high = Character.digit(value.charAt(i + 1), 16);
                int low = Character.digit(value.charAt(i + 2), 16);
                if (high >= 0 && low >= 0) {
                    out.append((char) ((high << 4) | low));
                    i += 2;
                    continue;
                }
            }
            out.append(ch);
        }
        return out.toString();
    }

    private static String stripControlChars(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch >= 0x20 && ch != 0x7F) {
                out.append(ch);
            }
        }
        return out.toString();
    }

}
