package cn.iocoder.yudao.module.saas.framework.module;

import cn.hutool.core.util.StrUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 可选模块开关（Servlet 层强制拦截）
 *
 * 为什么不用 @ConditionalOnProperty 直接关 Controller：
 * 试过，注解确实编进了 class，运行时却没挡住 —— 这套框架里 Controller 的注册路径
 * 不完全是标准组件扫描，条件注解在它身上不可靠。
 * Servlet Filter 在 Controller 之前执行，与 Bean 怎么注册无关，挡得住就是挡得住。
 *
 * 目标服务器是 4核4G：这些模块不是每个客户都用，默认关闭能省内存也省攻击面。
 * 关闭后请求直接 404，不经过业务代码，也不打数据库。
 *
 * 开关（application-*.yaml，可用环境变量覆盖）：
 *   saas.modules.kb.enabled   品牌知识库（默认 false）
 *
 * 大屏没有开关，是刻意的：它只是前端一页 + 三个只读聚合接口，不额外占内存，
 * 而且它是产品的一部分，默认就该能用。真要不给某客户用，在 nginx 里
 * 删掉 `location /screen` 与 `/admin-api/saas/screen/public/` 两段即可 ——
 * 在 Java 层加开关只会多一处要维护的开关状态。
 */
@Slf4j
@Component
@Order(Integer.MIN_VALUE + 100)   // 尽量早，但要排在安全/租户之后
public class ModuleSwitchFilter extends OncePerRequestFilter {

    @Value("${saas.modules.kb.enabled:false}")
    private boolean kbEnabled;

    /** 前缀 → 开关名。加模块只改这里。 */
    private Map<String, String> rules() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("/saas/kb/", "kb");
        return m;
    }

    private boolean isEnabled(String module) {
        return switch (module) {
            case "kb" -> kbEnabled;
            default -> true;
        };
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        // requestURI 带 contextPath，取业务路径部分来匹配
        String path = uri.replaceFirst("^/admin-api", "");

        for (Map.Entry<String, String> e : rules().entrySet()) {
            if (path.startsWith(e.getKey()) && !isEnabled(e.getValue())) {
                // 404 而不是 403：对外不暴露「这里有个被关掉的模块」，
                // 扫描器看到的就是「这个路径不存在」。
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"code\":404,\"data\":null,\"msg\":\"Not Found\"}");
                if (log.isDebugEnabled()) {
                    log.debug("[module-switch] 模块 {} 已关闭，拦截 {}", e.getValue(), StrUtil.subPre(path, 80));
                }
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
