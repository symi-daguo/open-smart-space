/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * kb.search 的注册一致性。
 *
 * <p>三处必须同时存在，缺一处就会出现「目录里有、模型看不到」或「模型能调、网关拒绝」：
 * ① AgentKeyService.TOOL_CATALOG（对外宣称）
 * ② AgentChatToolSchema.DEFS（给模型的参数 schema）
 * ③ KbSearchTool（真正执行）
 */
public class KbToolRegistrationTest {

    @Test
    @SuppressWarnings("unchecked")
    void catalog_and_schema_must_both_declare_kb_search() throws Exception {
        Field f1 = AgentKeyService.class.getDeclaredField("TOOL_CATALOG");
        f1.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<AgentToolCatalogRespVO> catalog = (List<AgentToolCatalogRespVO>) f1.get(null);
        boolean inCatalog = catalog.stream()
                .anyMatch(o -> "kb.search".equals(o.getToolName()));
        assertTrue(inCatalog, "TOOL_CATALOG 里缺少 kb.search，网关会拒绝该工具");

        Field f2 = AgentChatToolSchema.class.getDeclaredField("DEFS");
        f2.setAccessible(true);
        Map<String, ?> defs = (Map<String, ?>) f2.get(null);
        assertTrue(defs.containsKey("kb.search"), "DEFS 里缺少 kb.search，模型看不到这个工具");
        assertFalse(((List<?>) defs.get("kb.search")).isEmpty(), "kb.search 至少要声明 query 参数");
    }

}
