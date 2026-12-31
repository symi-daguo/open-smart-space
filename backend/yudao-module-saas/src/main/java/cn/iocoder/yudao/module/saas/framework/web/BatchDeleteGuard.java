/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

/**
 * 批量删除闸门
 *
 * 背景（用户明确要求）：删除要谨慎，**尤其批量删除要禁止**，避免一次误操作把数据清空。
 *
 * 现状盘查结果：项目里有 6 个 {@code DELETE /delete-list} 接口
 * （客户、项目、产品、方案、方案材料、客户产品库），实现是
 * {@code deleteXxxList(List<Long> ids)} —— **没有条数上限，也没有审计日志**。
 * 权限点上确实没配 delete-list（普通角色调不了），但**超管走 hasAnySuperAdmin 绕过权限检查**，
 * 也就是超管误点一次「全选删除」就能把客户表清空。
 *
 * 为什么用拦截器而不是改 6 个 Controller：
 *   ① 一处生效，以后新加 delete-list 也自动受管；
 *   ② 不碰业务代码，避免不同人维护的模块各写一套校验（迟早不一致）。
 *
 * 阈值 50：正常业务里「一次性删 50 条以上」几乎一定是误操作（全选）。
 * 真要清库应该走 SQL 或专门的运维流程，而不是在界面上点。
 */
@Slf4j
@Component
public class BatchDeleteGuard implements HandlerInterceptor {

    /** 单次批量删除的硬上限 */
    static final int MAX_BATCH_DELETE = 50;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!"DELETE".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        if (uri == null || !uri.contains("delete-list")) {
            return true;
        }

        int count = countIds(request);
        if (count <= MAX_BATCH_DELETE) {
            // 放行也留痕：真出事时要能回答「谁在什么时候批量删了哪批 id、多少条」。
            // 只记前 10 个 id，避免一条日志几 KB（完整参数在 infra_api_access_log 里）
            audit(request, uri, count);
            return true;
        }

        log.warn("[preHandle][拦截批量删除 uri({}) 条数({}) 超过上限({})]", uri, count, MAX_BATCH_DELETE);
        // 不用抛异常：拦截器里的异常要绕一圈才到 GlobalExceptionHandler，
        // 直接写响应最确定（业务码 1_100_053_000 → 1100053000）
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":1100053000,\"data\":null,\"msg\":\""
                + "批量删除被拒绝：单次最多 " + MAX_BATCH_DELETE + " 条，本次 " + count
                + " 条。请分批操作或改用运维流程（防止误操作清空数据）\"}");
        return false;
    }

    /** 审计：批量删除放行时记录操作者、接口、条数与 id 样本 */
    private void audit(HttpServletRequest request, String uri, int count) {
        try {
            // 必须走 SecurityFrameworkUtils：request 属性里没有登录态，
            // 直接 getAttribute("loginUserId") 永远是 null（实测踩过）
            Long userId = cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
            String sample = sampleIds(request);
            log.info("[audit][批量删除 userId({}) uri({}) count({}) ids({}) ip({})]",
                    userId, uri, count, sample, request.getRemoteAddr());
        } catch (Exception e) {
            // 审计失败不能影响业务
            log.warn("[audit][批量删除审计记录失败]", e);
        }
    }

    /** 取前 10 个 id 做样本 */
    private String sampleIds(HttpServletRequest request) {
        String[] values = request.getParameterValues("ids");
        if (values == null || values.length == 0) {
            return "-";
        }
        StringBuilder sb = new StringBuilder();
        int taken = 0;
        for (String v : values) {
            if (v == null || v.isBlank()) {
                continue;
            }
            for (String one : v.split(",")) {
                if (taken >= 10) {
                    sb.append(",...");
                    return sb.toString();
                }
                if (taken > 0) {
                    sb.append(',');
                }
                sb.append(one.trim());
                taken++;
            }
        }
        return sb.toString();
    }

    /** 兼容 ids=1,2,3 和 ids=1&ids=2&ids=3 两种传法 */
    static int countIds(HttpServletRequest request) {
        String[] values = request.getParameterValues("ids");
        if (values == null || values.length == 0) {
            return 0;
        }
        int count = 0;
        for (String v : values) {
            if (v == null || v.isBlank()) {
                continue;
            }
            count += v.split(",").length;
        }
        return count;
    }
}
