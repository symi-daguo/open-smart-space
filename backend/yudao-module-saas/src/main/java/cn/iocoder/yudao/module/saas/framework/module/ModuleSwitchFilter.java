/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.module;

import cn.iocoder.yudao.framework.common.enums.WebFilterOrderEnum;
import cn.iocoder.yudao.module.saas.service.system.ModuleService;
import jakarta.annotation.Resource;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 板块开关的 Servlet 层门禁。
 *
 * <p>为什么不用 {@code @ConditionalOnProperty} 直接关 Controller：
 * 条件注解只在启动时生效，客户在界面上打开开关必须重启才回来；而且 Bean 一旦不注册，
 * 想再打开就只能改配置文件。Servlet Filter 在 Controller 之前执行，
 * 与 Bean 怎么注册无关，运行时切开关立即生效。
 *
 * <p>顺序必须排在 {@code TenantContextWebFilter}（-104）之后：开关按租户隔离，
 * 太早拿不到 tenant-id，会把所有租户都按默认值处理。
 *
 * <p>关闭后返回 404 而不是 403：对外不暴露「这里有个被关掉的模块」，
 * 扫描器看到的就是「这个路径不存在」。
 */
@Slf4j
@Component
@Order(WebFilterOrderEnum.TENANT_CONTEXT_FILTER + 2)
public class ModuleSwitchFilter extends OncePerRequestFilter {

    private static final String ADMIN_PREFIX = "/admin-api";
    private static final String APP_PREFIX = "/app-api";

    @Resource
    private ModuleService moduleService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        String path = resolveBusinessPath(request);
        if (path != null && path.startsWith("/saas/module")) {
            // 板块管理自身永远放行，否则关掉最后一个板块后就再也打不开了
            chain.doFilter(request, response);
            return;
        }
        if (path != null && !moduleService.isApiEnabled(path)) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":404,\"data\":null,\"msg\":\"Not Found\"}");
            if (log.isDebugEnabled()) {
                log.debug("[module-switch] 拦截已关闭板块的请求：{}", path);
            }
            return;
        }
        chain.doFilter(request, response);
    }

    /**
     * 去掉 contextPath 与 /admin-api、/app-api 前缀，得到业务路径。
     * 不是这两个前缀的请求（静态资源、actuator）返回 null，直接放行。
     */
    private String resolveBusinessPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if (uri.startsWith(ADMIN_PREFIX)) {
            return uri.substring(ADMIN_PREFIX.length());
        }
        if (uri.startsWith(APP_PREFIX)) {
            return uri.substring(APP_PREFIX.length());
        }
        return null;
    }
}