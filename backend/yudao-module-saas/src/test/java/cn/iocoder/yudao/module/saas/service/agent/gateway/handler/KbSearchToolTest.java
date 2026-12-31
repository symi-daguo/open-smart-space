/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.kb.KbRetrieveService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * kb.search 的行为验证（不依赖数据库与模型）。
 *
 * <p>这几条都是「接错一处就静默出错」的地方：
 * 租户取自上下文而不是参数、空结果要给 note、topK 要钳位、片段要截断。
 */
public class KbSearchToolTest {

    private KbRetrieveService kb;
    private KbSearchTool tool;
    private AgentCallContext ctx;

    @BeforeEach
    void setUp() {
        kb = mock(KbRetrieveService.class);
        tool = new KbSearchTool();
        // 用反射注入，避免为了测试改生产代码加 setter
        try {
            java.lang.reflect.Field f = KbSearchTool.class.getDeclaredField("kbRetrieveService");
            f.setAccessible(true);
            f.set(tool, kb);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        ctx = new AgentCallContext(1001L, 77L, 50, "test-key");
    }

    @Test
    void 命中时返回文档名_章节_分数_正文() {
        KbRetrieveService.RetrievalResult.Hit hit = new KbRetrieveService.RetrievalResult.Hit(
                1L, "验收标准.md", 3, "第2章 > 2.1", "每个点位需拍照留档……", 0.8123);
        when(kb.retrieve(anyLong(), any(), anyString(), anyInt(), any()))
                .thenReturn(new KbRetrieveService.RetrievalResult("ctx", List.of(hit)));

        Map<String, Object> params = new HashMap<>();
        params.put("query", "验收标准");

        AgentToolResult r = tool.execute(params, ctx);
        Map<String, Object> data = asMap(r);

        assertEquals(1, data.get("total"));
        List<?> hits = (List<?>) data.get("hits");
        Map<?, ?> row = (Map<?, ?>) hits.get(0);
        assertEquals("验收标准.md", row.get("doc"));
        assertEquals("第2章 > 2.1", row.get("heading"));
        assertEquals(0.812, row.get("score"), "分数保留三位");
        assertTrue(String.valueOf(row.get("content")).startsWith("每个点位"));
    }

    @Test
    void 租户只取上下文_模型传的_tenantId_无效() {
        when(kb.retrieve(anyLong(), any(), anyString(), anyInt(), any()))
                .thenReturn(KbRetrieveService.RetrievalResult.empty());

        Map<String, Object> params = new HashMap<>();
        params.put("query", "政策");
        params.put("tenantId", 999L);          // 恶意/误传：必须被忽略
        tool.execute(params, ctx);

        ArgumentCaptor<Long> tenant = ArgumentCaptor.forClass(Long.class);
        verify(kb).retrieve(tenant.capture(), any(), eq("政策"), anyInt(), any());
        assertEquals(77L, tenant.getValue(), "租户必须来自 AgentCallContext");
    }

    @Test
    void 空结果给出明确提示_避免模型编造() {
        when(kb.retrieve(anyLong(), any(), anyString(), anyInt(), any()))
                .thenReturn(KbRetrieveService.RetrievalResult.empty());

        Map<String, Object> params = new HashMap<>();
        params.put("query", "库里没有的东西");

        Map<String, Object> data = asMap(tool.execute(params, ctx));
        assertEquals(0, data.get("total"));
        assertTrue(String.valueOf(data.get("note")).contains("没有匹配"));
        assertTrue(String.valueOf(data.get("note")).contains("不要"));
    }

    @Test
    void 缺少query不抛异常_返回可读提示() {
        Map<String, Object> data = asMap(tool.execute(new HashMap<>(), ctx));
        assertEquals(0, data.get("total"));
        assertTrue(String.valueOf(data.get("note")).contains("query"));
        verifyNoInteractions(kb);
    }

    @Test
    void topK钳位到10() {
        when(kb.retrieve(anyLong(), any(), anyString(), anyInt(), any()))
                .thenReturn(KbRetrieveService.RetrievalResult.empty());

        Map<String, Object> params = new HashMap<>();
        params.put("query", "x");
        params.put("topK", 99);
        tool.execute(params, ctx);

        verify(kb).retrieve(anyLong(), any(), eq("x"), eq(10), any());
    }

    @Test
    void 超长片段截断到800字() {
        String longText = "字".repeat(1500);
        KbRetrieveService.RetrievalResult.Hit hit = new KbRetrieveService.RetrievalResult.Hit(
                1L, "长文档.md", 0, null, longText, 0.9);
        when(kb.retrieve(anyLong(), any(), anyString(), anyInt(), any()))
                .thenReturn(new KbRetrieveService.RetrievalResult("c", List.of(hit)));

        Map<String, Object> params = new HashMap<>();
        params.put("query", "长");

        Map<String, Object> data = asMap(tool.execute(params, ctx));
        Map<?, ?> row = (Map<?, ?>) ((List<?>) data.get("hits")).get(0);
        String content = String.valueOf(row.get("content"));
        assertEquals(801, content.length(), "800 字 + 省略号");
        assertTrue(content.endsWith("…"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(AgentToolResult r) {
        return (Map<String, Object>) r.getData();
    }
}
