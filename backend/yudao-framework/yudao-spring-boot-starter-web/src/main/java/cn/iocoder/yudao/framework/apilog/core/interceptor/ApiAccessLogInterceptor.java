package cn.iocoder.yudao.framework.apilog.core.interceptor;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.apilog.core.filter.ApiAccessLogFilter;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.common.util.spring.SpringUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StopWatch;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;

/**
 * API 访问日志 Interceptor
 *
 * 目的：在非 prod 环境时，打印 request 和 response 两条日志到日志文件（控制台）中。
 *
 * @author 芋道源码
 */
@Slf4j
public class ApiAccessLogInterceptor implements HandlerInterceptor {

    public static final String ATTRIBUTE_HANDLER_METHOD = "HANDLER_METHOD";

    private static final String ATTRIBUTE_STOP_WATCH = "ApiAccessLogInterceptor.StopWatch";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 记录 HandlerMethod，提供给 ApiAccessLogFilter 使用
        HandlerMethod handlerMethod = handler instanceof HandlerMethod ? (HandlerMethod) handler : null;
        if (handlerMethod != null) {
            request.setAttribute(ATTRIBUTE_HANDLER_METHOD, handlerMethod);
        }

        // 打印 request 日志
        if (!SpringUtils.isProd()) {
            ApiAccessLog accessLogAnnotation = ApiAccessLogFilter.getApiAccessLogAnnotation(handlerMethod);
            // requestEnable=false 的接口（如 MCP tools/call）请求体可能含手机号、地址等个人信息，
            // 连读取都不做，只留一行 URL 与耗时；工具名与结果码由 Agent 审计表记录。
            if (accessLogAnnotation != null && !accessLogAnnotation.requestEnable()) {
                log.info("[preHandle][开始请求 URL({}) 请求体不记录]", request.getRequestURI());
            } else {
                Map<String, String> queryString = ServletUtils.getParamMap(request);
                String requestBody = ServletUtils.getBody(request);
                if (CollUtil.isEmpty(queryString) && StrUtil.isEmpty(requestBody)) {
                    log.info("[preHandle][开始请求 URL({}) 无参数]", request.getRequestURI());
                } else {
                    // 与访问日志入库使用相同的脱敏规则，避免密码、令牌、注解声明的凭据打印到日志文件
                    String[] sanitizeKeys = accessLogAnnotation != null ? accessLogAnnotation.sanitizeKeys() : null;
                    log.info("[preHandle][开始请求 URL({}) 参数({})]", request.getRequestURI(), StrUtil.isNotBlank(requestBody)
                            ? ApiAccessLogFilter.sanitizeJson(requestBody, sanitizeKeys)
                            : ApiAccessLogFilter.sanitizeMap(queryString, sanitizeKeys));
                }
            }
            // 计时
            StopWatch stopWatch = new StopWatch();
            stopWatch.start();
            request.setAttribute(ATTRIBUTE_STOP_WATCH, stopWatch);
            // 已删除 printHandlerMethodPosition(handlerMethod)：它为了打印「Controller 方法路径」一行，
            // 每个请求都用 FileUtil.readUtf8Lines 去读 src/main/java/XxxController.java。
            // jar 部署时 ResourceUtil.getResource 返回 jar:file:...!/BOOT-INF/classes/...，
            // 路径替换（/target/classes/ → /src/main/java/）不生效 → 每次 FileNotFoundException，
            // 被 catch (Exception ignore) 吞掉。21 个日志文件里「Controller 方法路径」出现 0 次，
            // 说明从来没成功过，纯开销。
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 打印 response 日志
        if (!SpringUtils.isProd()) {
            StopWatch stopWatch = (StopWatch) request.getAttribute(ATTRIBUTE_STOP_WATCH);
            stopWatch.stop();
            log.info("[afterCompletion][完成请求 URL({}) 耗时({} ms)]",
                    request.getRequestURI(), stopWatch.getTotalTimeMillis());
        }
    }

}
