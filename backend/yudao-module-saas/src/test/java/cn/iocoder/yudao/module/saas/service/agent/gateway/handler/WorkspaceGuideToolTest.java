/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.service.agent.AgentKeyService;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.system.ModuleService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * workspace.guide 回归（v1.0.24）：指南里每个板块的 tools 必须来自工具目录，而不是手写常量。
 * 历史上 1.0.23 新增的 5 个写工具没有同步到指南，外部 Agent 看不到这些工具。
 */
public class WorkspaceGuideToolTest {

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> modulesOf(AgentToolResult result) {
        Map<String, Object> data = (Map<String, Object>) result.getData();
        return (List<Map<String, Object>>) data.get("modules");
    }

    @SuppressWarnings("unchecked")
    private static List<String> toolsOf(List<Map<String, Object>> modules, String code) {
        return modules.stream()
                .filter(m -> code.equals(m.get("code")))
                .findFirst()
                .map(m -> (List<String>) m.get("tools"))
                .orElseThrow();
    }

    @Test
    public void guideModuleToolsShouldComeFromCatalog() throws Exception {
        AgentKeyService keyService = mock(AgentKeyService.class);
        when(keyService.getToolCatalog()).thenReturn(List.of(
                catalog("customer.query", "customer"),
                catalog("customer.campaign.create", "customer"),
                catalog("product.create", "product"),
                catalog("project.create", "project"),
                catalog("project.delivery.save", "project"),
                catalog("aftersale.ticket.create", "aftersale"),
                catalog("package.get", "iot")));
        ModuleService moduleService = mock(ModuleService.class);
        when(moduleService.getDisabledCodes()).thenReturn(Set.of("edu"));

        WorkspaceGuideTool tool = new WorkspaceGuideTool();
        setField(tool, "agentKeyService", keyService);
        setField(tool, "moduleService", moduleService);

        AgentToolResult result = tool.execute(Map.of(), null);
        List<Map<String, Object>> modules = modulesOf(result);

        assertTrue(toolsOf(modules, "customer").contains("customer.campaign.create"));
        assertTrue(toolsOf(modules, "product").contains("product.create"));
        assertTrue(toolsOf(modules, "project").containsAll(List.of("project.create", "project.delivery.save")));
        assertTrue(toolsOf(modules, "aftersale").contains("aftersale.ticket.create"));
        assertEquals(List.of("package.get"), toolsOf(modules, "iot"));

        // 板块开关状态仍然按 ModuleRegistry + 租户禁用集计算
        Map<String, Object> edu = modules.stream().filter(m -> "edu".equals(m.get("code"))).findFirst().orElseThrow();
        assertEquals(false, edu.get("enabled"));
    }

    private static AgentToolCatalogRespVO catalog(String name, String module) {
        AgentToolCatalogRespVO vo = new AgentToolCatalogRespVO(name, name, "low", name, false);
        vo.setModule(module);
        vo.setModuleName(module);
        vo.setModuleEnabled(true);
        return vo;
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}