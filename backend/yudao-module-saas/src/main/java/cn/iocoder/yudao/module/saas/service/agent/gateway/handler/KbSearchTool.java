/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.kb.KbRetrieveService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * kb.search —— 检索品牌知识库（只读，低风险）
 *
 * <p><b>为什么要有这个工具</b>：知识库（{@link KbRetrieveService}）原本只服务
 * {@code BrandKbController#ask} 这个独立问答接口，Agent 的 12 个工具全落在业务表上，
 * 一个都查不到知识库。结果就是：问「你们的验收标准是什么」这类问题，模型只能编，
 * 或者答「没有查询接口」。补上这一个工具，知识库才真正被 Agent 用起来。
 *
 * <p><b>为什么把 score 一起返回</b>：模型需要自己判断这条依据够不够硬。
 * 只给正文不给分数，它会把 0.36 的边缘命中当成铁律引用；
 * 给了分数，它可以答「资料里只提到……（相关度一般），建议确认」。
 *
 * <p><b>为什么检索为空要给 note</b>：空数组模型会自己找补，
 * 一句明确的「没有依据，请直说不知道」能显著降低编造率。
 */
@Component
public class KbSearchTool implements AgentToolHandler {

    /**
     * 单条片段回传给模型的字数上限。
     * 切块硬上限就是 800（KbTextSplitter 的 max），给到 800 才能拿到**完整一块**，
     * 截到 600 会把结论后半句切掉，模型只能猜 —— 这正是「答得不全」的主因之一。
     */
    private static final int SNIPPET_MAX = 800;

    /** topK 上限：给多了既烧 token 又降低精度 */
    private static final int TOP_K_MAX = 10;

    @Resource
    private KbRetrieveService kbRetrieveService;

    @Override
    public String toolName() {
        return "kb.search";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        String query = ctx.optString(params, "query");
        if (query == null || query.isBlank()) {
            // 参数缺失不要抛异常：抛了整轮对话就断了，返回可读提示让模型自己纠正
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("total", 0);
            data.put("hits", List.of());
            data.put("note", "缺少 query 参数：请先用一句话概括要查的主题再调用");
            return AgentToolResult.ofQuery(data, "kb.search|query=(空)");
        }

        int topK = TOP_K_MAX;
        Integer want = ctx.optInt(params, "topK");
        if (want != null && want > 0) {
            topK = Math.min(want, TOP_K_MAX);
        }
        Long brandId = ctx.optLong(params, "brandId");

        // tenantId 只从调用上下文取，绝不接受模型传进来的值 —— 否则等于把跨租户读取的口子交给了模型
        KbRetrieveService.RetrievalResult result =
                kbRetrieveService.retrieve(ctx.getTenantId(), brandId, query, topK, null);

        List<Map<String, Object>> hits = new ArrayList<>();
        if (result != null && !result.isEmpty()) {
            for (KbRetrieveService.RetrievalResult.Hit hit : result.hits()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("doc", hit.docName());
                if (hit.headingPath() != null && !hit.headingPath().isBlank()) {
                    row.put("heading", hit.headingPath());
                }
                row.put("docId", hit.docId());
                row.put("chunkIndex", hit.chunkIndex());
                row.put("score", hit.score() == null ? null : Math.round(hit.score() * 1000) / 1000.0);
                if (hit.source() != null) {
                    row.put("source", hit.source());
                }
                row.put("citation", hit.docName() + "#" + hit.chunkIndex());
                row.put("content", truncate(hit.content(), SNIPPET_MAX));
                hits.add(row);
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", hits.size());
        data.put("retrievalMode", result == null ? null : result.mode());
        data.put("hits", hits);
        if (hits.isEmpty()) {
            data.put("note", "知识库没有匹配内容。请直接说明「资料里没有这条」，不要根据常识补写具体参数、价格、承诺。");
        } else {
            data.put("note", "引用时请带上 citation（文档名#块序号）或文档名；score 低于 0.45 或 source=keyword 的只可作为线索，不要当结论。");
        }

        String paramsText = "kb.search|query=" + query + "|topK=" + topK
                + "|brand=" + (brandId == null ? "-" : brandId);
        return AgentToolResult.ofQuery(data, paramsText);
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        String t = text.strip();
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }
}
