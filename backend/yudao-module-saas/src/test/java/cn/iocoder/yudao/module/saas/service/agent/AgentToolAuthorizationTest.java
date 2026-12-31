/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 工具执行越权回归：
 *   ① allowedTools 为空只能拿到只读最小集，不能全开；
 *   ② 无对应业务权限的人不能执行写工具（即使手工 POST /tool/execute 绕过 buildTools）；
 *   ③ 有权限时工具列表按白名单正确收窄。
 */
public class AgentToolAuthorizationTest {

    private static AgentToolHandler handler(String name) {
        return new AgentToolHandler() {
            @Override
            public String toolName() {
                return name;
            }

            @Override
            public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
                return AgentToolResult.ofQuery("called", "{}");
            }
        };
    }

    private AgentChatToolService service(SecurityFrameworkService security) throws Exception {
        AgentKeyService keyService = mock(AgentKeyService.class);
        when(keyService.getToolCatalog()).thenReturn(List.of(
                new AgentToolCatalogRespVO("finance.voucher", "记一笔账", "high", "资金", true),
                new AgentToolCatalogRespVO("device.control", "控制设备", "high", "设备", true),
                new AgentToolCatalogRespVO("customer.create", "新建客户", "medium", "客户", false),
                new AgentToolCatalogRespVO("kb.search", "检索知识库", "low", "只读", false),
                new AgentToolCatalogRespVO("stock.query", "查询库存", "low", "只读", false)));

        AgentChatToolService svc = new AgentChatToolService(List.of(
                handler("finance.voucher"), handler("device.control"), handler("customer.create"),
                handler("kb.search"), handler("stock.query")));
        set(svc, "agentKeyService", keyService);
        if (security != null) {
            set(svc, "securityFrameworkService", security);
        }
        return svc;
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = AgentChatToolService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private static List<String> names(List<Map<String, Object>> tools) {
        return tools.stream()
                .map(t -> String.valueOf(((Map<String, Object>) t.get("function")).get("name")))
                .toList();
    }

    @Test
    void allowedTools为空时只下发只读最小集_不包含任何写工具() throws Exception {
        SecurityFrameworkService security = mock(SecurityFrameworkService.class);
        when(security.hasPermission(anyString())).thenReturn(true);

        List<String> names = names(service(security).buildTools(null));

        assertTrue(names.contains("kb.search"));
        assertTrue(names.contains("stock.query"));
        assertFalse(names.contains("finance.voucher"), "空配置不能把记账工具开放出去");
        assertFalse(names.contains("device.control"), "空配置不能把设备控制开放出去");
        assertFalse(names.contains("customer.create"), "空配置不能把写工具开放出去");
    }

    @Test
    void 无财务权限时记账工具不下发且执行被拒() throws Exception {
        SecurityFrameworkService security = mock(SecurityFrameworkService.class);
        when(security.hasPermission("saas:finance:voucher:create")).thenReturn(false);
        when(security.hasPermission("saas:iot:device:control")).thenReturn(false);
        when(security.hasPermission("saas:kb:chat:query")).thenReturn(true);
        when(security.hasPermission("saas:stock:balance:query")).thenReturn(true);

        AgentChatToolService svc = service(security);

        // 显式授权了 finance.voucher，但没有财务权限，仍不能下发
        assertFalse(names(svc.buildTools(List.of("finance.voucher"))).contains("finance.voucher"));

        // 绕过 buildTools 直接调执行口，必须被拒
        ServiceException ex = assertThrows(ServiceException.class,
                () -> svc.execute("finance.voucher", Map.of()));
        assertTrue(ex.getMessage().contains("无权执行工具"));
    }

    @Test
    void 有权限时白名单按配置收窄() throws Exception {
        SecurityFrameworkService security = mock(SecurityFrameworkService.class);
        when(security.hasPermission(anyString())).thenReturn(true);

        List<String> names = names(service(security).buildTools(List.of("kb.search")));

        assertEquals(List.of("kb.search"), names);
    }
}
