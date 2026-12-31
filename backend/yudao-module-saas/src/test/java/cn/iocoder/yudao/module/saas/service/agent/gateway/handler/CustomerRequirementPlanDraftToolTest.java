/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.RequirementPlanDraftRespVO;
import cn.iocoder.yudao.module.saas.service.agent.AgentChatToolSchema;
import cn.iocoder.yudao.module.saas.service.agent.AgentChatToolService;
import cn.iocoder.yudao.module.saas.service.agent.AgentKeyService;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.reception.ReceptionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * MCP / 站内助手等价入口 customer.requirement.planDraft 注册与双权限校验。
 */
class CustomerRequirementPlanDraftToolTest {

    private static Object staticField(Class<?> clazz, String name) throws Exception {
        Field f = clazz.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    @Test
    @DisplayName("工具目录 / Schema 均注册 customer.requirement.planDraft 且参数一致")
    void registeredInCatalogAndSchema() throws Exception {
        @SuppressWarnings("unchecked")
        List<AgentToolCatalogRespVO> catalog = (List<AgentToolCatalogRespVO>) staticField(AgentKeyService.class, "TOOL_CATALOG");
        AgentToolCatalogRespVO item = catalog.stream()
                .filter(c -> "customer.requirement.planDraft".equals(c.getToolName()))
                .findFirst().orElse(null);
        assertNotNull(item, "TOOL_CATALOG 缺少 customer.requirement.planDraft");
        assertEquals("medium", item.getRiskLevel());
        assertEquals(Boolean.FALSE, item.getNeedConfirm());

        @SuppressWarnings("unchecked")
        Map<String, List<?>> defs = (Map<String, List<?>>) staticField(AgentChatToolSchema.class, "DEFS");
        List<?> params = defs.get("customer.requirement.planDraft");
        assertNotNull(params, "DEFS 缺少 customer.requirement.planDraft");
        String schema = params.toString();
        assertTrue(schema.contains("requirementId"));
        assertTrue(schema.contains("force"));
    }

    @Test
    @DisplayName("Handler 调用统一服务并返回 planId / reused / 设计器地址")
    void handlerCallsServiceAndReturnsDesignerUrl() throws Exception {
        ReceptionService receptionService = mock(ReceptionService.class);
        RequirementPlanDraftRespVO resp = new RequirementPlanDraftRespVO();
        resp.setPlanId(88L);
        resp.setPlanNo("FA2026122800001");
        resp.setPlanName("演示客户 · 需求确认方案草稿");
        resp.setReused(true);
        resp.setPlanStatus(1);
        resp.setRequirementId(11L);
        resp.setReceptionId(22L);
        resp.setCustomerId(33L);
        resp.setReceptionStatus(2);
        resp.setReceptionStatusLabel("已转方案");
        when(receptionService.generatePlanDraft(11L, true)).thenReturn(resp);

        CustomerRequirementPlanDraftTool tool = new CustomerRequirementPlanDraftTool();
        setField(tool, "receptionService", receptionService);
        AgentCallContext ctx = new AgentCallContext(1L, 1L, 100, "test");
        AgentToolResult result = tool.execute(Map.of("requirementId", "11", "force", true), ctx);

        assertEquals(88L, result.getBizId());
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) result.getData();
        assertEquals(88L, data.get("planId"));
        assertEquals(Boolean.TRUE, data.get("reused"));
        assertEquals("/plan/designer?id=88", data.get("designerUrl"));
        assertEquals("已转方案", data.get("receptionStatusLabel"));
        verify(receptionService).generatePlanDraft(11L, true);
    }

    @Test
    @DisplayName("助手工具白名单要求同时具备客户更新与方案创建权限")
    void assistantRequiresBothPermissions() throws Exception {
        AgentToolHandler handler = new AgentToolHandler() {
            @Override public String toolName() { return "customer.requirement.planDraft"; }
            @Override public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
                return AgentToolResult.ofWrite(Map.of("planId", 1L), 1L, "test");
            }
        };
        AgentKeyService keyService = mock(AgentKeyService.class);
        when(keyService.getToolCatalog()).thenReturn(List.of(
                new AgentToolCatalogRespVO("customer.requirement.planDraft", "需求单生成方案草稿",
                        "medium", "需求确认单生成方案草稿", false)));
        AgentChatToolService svc = new AgentChatToolService(List.of(handler));
        setField(svc, "agentKeyService", keyService);

        SecurityFrameworkService security = mock(SecurityFrameworkService.class);
        when(security.hasPermission(anyString())).thenReturn(false);
        when(security.hasPermission("saas:customer:update")).thenReturn(true);
        setField(svc, "securityFrameworkService", security);

        // 仅客户更新权限、缺方案创建权限：不下发且不能执行
        assertEquals(0, svc.buildTools(List.of("customer.requirement.planDraft")).size());
        assertThrows(Exception.class, () -> svc.execute("customer.requirement.planDraft", Map.of("requirementId", 1L)));

        // 两个权限都有：可下发可执行
        when(security.hasPermission("saas:plan:create")).thenReturn(true);
        assertEquals(1, svc.buildTools(List.of("customer.requirement.planDraft")).size());
        assertNotNull(svc.execute("customer.requirement.planDraft", Map.of("requirementId", 1L)));
        verify(security, atLeastOnce()).hasPermission("saas:plan:create");
    }
}