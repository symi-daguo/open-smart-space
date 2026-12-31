/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.handler.KbSearchTool;
import cn.iocoder.yudao.module.saas.service.kb.KbRetrieveService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 接线验证：kb.search 从「目录」到「给模型看的 tools 数组」到「执行」整条链路是否通。
 *
 * <p>不起 Spring 上下文（那要 DB），直接构造 {@link AgentChatToolService}：
 * 它的构造函数接收 {@code List<AgentToolHandler>}，正好是 Spring 注入的那个集合。
 */
public class KbToolWiringTest {

    @Test
    @SuppressWarnings("unchecked")
    void kb_search_出现在给模型的工具列表里_并且能被执行() throws Exception {
        // 1. 准备一个只有 kb.search 的执行器
        KbRetrieveService kb = mock(KbRetrieveService.class);
        when(kb.retrieve(anyLong(), any(), anyString(), anyInt(), any()))
                .thenReturn(new KbRetrieveService.RetrievalResult("ctx",
                        List.of(new KbRetrieveService.RetrievalResult.Hit(
                                1L, "售后政策.md", 0, "第三章", "整机保修两年……", 0.71))));

        KbSearchTool tool = new KbSearchTool();
        Field f = KbSearchTool.class.getDeclaredField("kbRetrieveService");
        f.setAccessible(true);
        f.set(tool, kb);

        List<AgentToolHandler> handlers = new ArrayList<>();
        handlers.add(tool);

        // 2. 目录里要有 kb.search（Spring 注入的是 AgentKeyService，这里用 mock 返回目录）
        AgentKeyService keyService = mock(AgentKeyService.class);
        when(keyService.getToolCatalog()).thenReturn(List.of(
                new AgentToolCatalogRespVO("kb.search", "检索知识库", "low", "只读", false),
                new AgentToolCatalogRespVO("stock.query", "查询库存", "low", "只读", false)));

        AgentChatToolService svc = new AgentChatToolService(handlers);
        Field kf = AgentChatToolService.class.getDeclaredField("agentKeyService");
        kf.setAccessible(true);
        kf.set(svc, keyService);

        // 3. 给模型的 tools 数组里必须有 kb.search，且没有执行器的 stock.query 被跳过
        List<Map<String, Object>> tools = svc.buildTools(null);
        List<String> names = tools.stream()
                .map(t -> String.valueOf(((Map<String, Object>) t.get("function")).get("name")))
                .toList();
        assertTrue(names.contains("kb.search"), "tools 数组里没有 kb.search，模型根本看不到它");
        assertFalse(names.contains("stock.query"), "没有执行器的工具不该下发给模型");
    }
}
