/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.server.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 应用层文档 / 监控路径保护单测。
 */
class DocumentationExposureBlockFilterTest {

    private static final List<String> BLOCKED_PATHS = List.of(
            "/doc.html",
            "/doc.html/",
            "/doc.html/index.html",
            "/swagger-ui.html",
            "/swagger-ui",
            "/swagger-ui/index.html",
            "/v3/api-docs",
            "/v3/api-docs/swagger-config",
            "/v3/api-docs/all",
            "/swagger-resources",
            "/swagger-resources/configuration/ui",
            "/webjars/knife4j/4.5.0/css/style.css",
            "/druid",
            "/druid/index.html",
            "/actuator",
            "/actuator/health",
            "/actuator/env"
    );

    private static final List<String> ALLOWED_PATHS = List.of(
            "/admin-api/saas/brand/get",
            "/admin-api/doc.html",
            "/app-api/member/user/get",
            "/assets/app.js",
            "/favicon.ico",
            "/doc.htmlx",
            "/error",
            "/actuatorx",
            "/admin-api/%E0%A4%A",
            "/admin-api/%zz"
    );

    private static MockEnvironment prodEnvironment() {
        return new MockEnvironment()
                .withProperty("knife4j.enable", "false")
                .withProperty("springdoc.api-docs.enabled", "false")
                .withProperty("springdoc.swagger-ui.enabled", "false");
    }

    @Test
    @DisplayName("生产关闭文档：全部文档/监控路径在应用层返回 404，且不进入后续链路")
    void prodDisabled_blocksAllProtectedPaths() throws Exception {
        DocumentationExposureBlockFilter filter = new DocumentationExposureBlockFilter(prodEnvironment());
        for (String path : BLOCKED_PATHS) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicBoolean chainCalled = new AtomicBoolean(false);
            filter.doFilter(request, response, (req, res) -> chainCalled.set(true));
            assertEquals(404, response.getStatus(), "路径应返回 404: " + path);
            assertFalse(chainCalled.get(), "路径不应进入后续链路: " + path);
        }
    }

    @Test
    @DisplayName("任一文档开关关闭即 fail-closed：knife4j / api-docs / swagger-ui")
    void anySwitchDisabled_blocksDocumentation() throws Exception {
        List<MockEnvironment> environments = new ArrayList<>();
        environments.add(new MockEnvironment().withProperty("knife4j.enable", "false"));
        environments.add(new MockEnvironment().withProperty("springdoc.api-docs.enabled", "false"));
        environments.add(new MockEnvironment().withProperty("springdoc.swagger-ui.enabled", "false"));
        for (MockEnvironment environment : environments) {
            DocumentationExposureBlockFilter filter = new DocumentationExposureBlockFilter(environment);
            for (String path : List.of("/doc.html", "/webjars/knife4j/x.css", "/v3/api-docs/swagger-config")) {
                MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
                MockHttpServletResponse response = new MockHttpServletResponse();
                AtomicBoolean chainCalled = new AtomicBoolean(false);
                filter.doFilter(request, response, (req, res) -> chainCalled.set(true));
                assertEquals(404, response.getStatus(), "环境=" + environment + " 路径=" + path);
                assertFalse(chainCalled.get());
            }
        }
    }

    @Test
    @DisplayName("文档开启（本地/开发默认）：不拦截任何文档或业务路径")
    void docsEnabled_doesNotBlockAnything() throws Exception {
        MockEnvironment enabled = new MockEnvironment()
                .withProperty("knife4j.enable", "true")
                .withProperty("springdoc.api-docs.enabled", "true")
                .withProperty("springdoc.swagger-ui.enabled", "true");
        // 属性缺省时同样按开发默认开启处理
        List<MockEnvironment> environments = List.of(enabled, new MockEnvironment());
        for (MockEnvironment environment : environments) {
            DocumentationExposureBlockFilter filter = new DocumentationExposureBlockFilter(environment);
            for (String path : BLOCKED_PATHS) {
                MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
                MockHttpServletResponse response = new MockHttpServletResponse();
                AtomicBoolean chainCalled = new AtomicBoolean(false);
                filter.doFilter(request, response, (req, res) -> chainCalled.set(true));
                assertEquals(200, response.getStatus(), "路径不应被拦截: " + path);
                assertTrue(chainCalled.get(), "路径应进入后续链路: " + path);
            }
        }
    }

    @Test
    @DisplayName("文档关闭时业务接口与静态资源不受影响，且不做子串误伤")
    void prodDisabled_allowsBusinessAndStaticPaths() throws Exception {
        DocumentationExposureBlockFilter filter = new DocumentationExposureBlockFilter(prodEnvironment());
        for (String path : ALLOWED_PATHS) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicBoolean chainCalled = new AtomicBoolean(false);
            filter.doFilter(request, response, (req, res) -> chainCalled.set(true));
            assertEquals(200, response.getStatus(), "路径不应被拦截: " + path);
            assertTrue(chainCalled.get(), "路径应进入后续链路: " + path);
        }
    }

    @Test
    @DisplayName("上下文路径与矩阵参数不影响路径识别")
    void contextPathAndMatrixParams_resolvedCorrectly() throws Exception {
        DocumentationExposureBlockFilter filter = new DocumentationExposureBlockFilter(prodEnvironment());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/saas/doc.html;jsessionid=abc");
        request.setContextPath("/saas");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        filter.doFilter(request, response, (req, res) -> chainCalled.set(true));
        assertEquals(404, response.getStatus());
        assertFalse(chainCalled.get());
    }

    @Test
    @DisplayName("编码 / 双重编码 / 点段 / 重复斜杠 / 大小写 / 矩阵参数变体均不能绕过")
    void encodedAndObfuscatedPaths_blocked() throws Exception {
        DocumentationExposureBlockFilter filter = new DocumentationExposureBlockFilter(prodEnvironment());
        List<String> bypassAttempts = List.of(
                "/%763/api-docs",
                "/%25763/api-docs",
                "/doc%2ehtml",
                "/%64%6f%63.html",
                "/%2fdoc.html",
                "//doc.html",
                "/./doc.html",
                "/assets/../doc.html",
                "/admin-api/../doc.html",
                "/admin-api/%2e%2e/doc.html",
                "/DOC.HTML",
                "/doc.html;foo=bar",
                "/v3;foo/api-docs",
                "/\\doc.html",
                "/actuator%2fhealth"
        );
        for (String path : bypassAttempts) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicBoolean chainCalled = new AtomicBoolean(false);
            filter.doFilter(request, response, (req, res) -> chainCalled.set(true));
            assertEquals(404, response.getStatus(), "变体路径应返回 404: " + path);
            assertFalse(chainCalled.get(), "变体路径不应进入后续链路: " + path);
        }
    }

}
