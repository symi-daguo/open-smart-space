/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchivePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.service.agent.AgentChatToolSchema;
import cn.iocoder.yudao.module.saas.service.agent.AgentKeyService;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.customer.CustomerContextService;
import cn.iocoder.yudao.module.saas.service.customer.QaArchiveService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * v1.0.25 客户问答闭环：MCP 侧新增工具（customer.context.query / customer.qa.archive / customer.qa.list）
 * 的目录注册、参数校验与归档落库口径。
 */
public class CustomerQaToolsTest {

    private final AgentCallContext ctx = new AgentCallContext(1L, 1L, 100, "test");

    @Test
    @SuppressWarnings("unchecked")
    void new_tools_must_exist_in_catalog_and_schema() throws Exception {
        Field f1 = AgentKeyService.class.getDeclaredField("TOOL_CATALOG");
        f1.setAccessible(true);
        List<AgentToolCatalogRespVO> catalog = (List<AgentToolCatalogRespVO>) f1.get(null);
        for (String name : List.of("customer.context.query", "customer.qa.archive", "customer.qa.list")) {
            assertTrue(catalog.stream().anyMatch(o -> name.equals(o.getToolName())), "TOOL_CATALOG 缺少 " + name);
        }
        Field f2 = AgentChatToolSchema.class.getDeclaredField("DEFS");
        f2.setAccessible(true);
        Map<String, ?> defs = (Map<String, ?>) f2.get(null);
        for (String name : List.of("customer.context.query", "customer.qa.archive", "customer.qa.list")) {
            assertTrue(defs.containsKey(name), "DEFS 缺少 " + name);
        }
        assertFalse(((List<?>) defs.get("customer.qa.archive")).isEmpty());
    }

    @Test
    void context_query_returns_found_false_when_customer_missing() {
        CustomerContextService contextService = mock(CustomerContextService.class);
        when(contextService.locate(null, "13800138000", null)).thenReturn(null);
        CustomerContextQueryTool tool = new CustomerContextQueryTool();
        ReflectionTestUtils.setField(tool, "customerContextService", contextService);

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("mobile", "13800138000");
        AgentToolResult result = tool.execute(params, ctx);
        Map<?, ?> data = (Map<?, ?>) result.getData();
        assertEquals(Boolean.FALSE, data.get("found"));
        assertNotNull(data.get("message"));
    }

    @Test
    void context_query_returns_aggregated_context() {
        CustomerContextService contextService = mock(CustomerContextService.class);
        CustomerDO customer = new CustomerDO();
        customer.setId(11L);
        customer.setName("测试客户");
        when(contextService.locate(11L, null, null)).thenReturn(customer);
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("customer", Map.of("customerId", 11L, "name", "测试客户"));
        context.put("receptions", List.of(Map.of("receptionId", 21L)));
        when(contextService.buildContext(11L)).thenReturn(context);

        CustomerContextQueryTool tool = new CustomerContextQueryTool();
        ReflectionTestUtils.setField(tool, "customerContextService", contextService);
        AgentToolResult result = tool.execute(Map.of("customerId", 11), ctx);
        Map<?, ?> data = (Map<?, ?>) result.getData();
        assertEquals(Boolean.TRUE, data.get("found"));
        assertEquals(11L, ((Map<?, ?>) data.get("customer")).get("customerId"));
        assertEquals(List.of(Map.of("receptionId", 21L)), data.get("receptions"));
    }

    @Test
    void qa_archive_tool_forces_mcp_source_and_robot_as_creator() {
        QaArchiveService archiveService = mock(QaArchiveService.class);
        when(archiveService.create(any(), eq(QaArchiveService.SOURCE_MCP), eq(1L))).thenReturn(88L);
        CustomerContextService contextService = mock(CustomerContextService.class);
        CustomerQaArchiveTool tool = new CustomerQaArchiveTool();
        ReflectionTestUtils.setField(tool, "qaArchiveService", archiveService);
        ReflectionTestUtils.setField(tool, "customerContextService", contextService);

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("customerId", 11);
        params.put("projectId", 5);
        params.put("question", "预算八万够不够做全屋灯光？");
        params.put("answer", "预算八万可以做全屋灯光+窗帘，建议分两级回路。");
        params.put("source", "manual");
        params.put("refs", "[{\"title\":\"方案标准\"}]");

        AgentToolResult result = tool.execute(params, ctx);
        Map<?, ?> data = (Map<?, ?>) result.getData();
        assertEquals(88L, result.getBizId());
        assertEquals(88L, data.get("archiveId"));
        assertEquals("mcp", data.get("source"));

        ArgumentCaptor<QaArchiveSaveReqVO> captor = ArgumentCaptor.forClass(QaArchiveSaveReqVO.class);
        verify(archiveService).create(captor.capture(), eq(QaArchiveService.SOURCE_MCP), eq(1L));
        assertEquals(11L, captor.getValue().getCustomerId());
        assertEquals(5L, captor.getValue().getProjectId());
        assertEquals("[{\"title\":\"方案标准\"}]", captor.getValue().getRefs());
    }

    @Test
    void qa_list_tool_clamps_page_size_and_requires_anchor() {
        QaArchiveService archiveService = mock(QaArchiveService.class);
        QaArchiveRespVO row = new QaArchiveRespVO();
        row.setId(1L);
        row.setQuestion("Q");
        row.setAnswer("A");
        row.setSource("mcp");
        row.setSourceLabel("MCP");
        when(archiveService.page(any())).thenReturn(new PageResult<>(List.of(row), 1L));

        CustomerQaListTool tool = new CustomerQaListTool();
        ReflectionTestUtils.setField(tool, "qaArchiveService", archiveService);

        AgentToolResult result = tool.execute(Map.of("customerId", 11, "pageSize", 999), ctx);
        assertEquals(1L, ((Map<?, ?>) result.getData()).get("total"));
        ArgumentCaptor<QaArchivePageReqVO> captor = ArgumentCaptor.forClass(QaArchivePageReqVO.class);
        verify(archiveService).page(captor.capture());
        assertEquals(50, captor.getValue().getPageSize());
        assertEquals(11L, captor.getValue().getCustomerId());

        assertThrows(RuntimeException.class, () -> tool.execute(Map.of(), ctx));
    }
}