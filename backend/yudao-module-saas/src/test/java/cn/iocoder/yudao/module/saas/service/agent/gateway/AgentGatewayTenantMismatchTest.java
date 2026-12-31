/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentInvokeReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentApiKeyDO;
import cn.iocoder.yudao.module.saas.service.agent.AgentKeyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.lang.reflect.Field;
import java.util.List;

import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_KEY_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 跨租户 key 回归：key 查询已经忽略租户，必须显式校验「请求头租户 == key 归属租户」。
 *
 * <p>否则 A 租户的 key 带 B 租户的 tenant-id 就能在 B 的上下文里执行工具。
 */
public class AgentGatewayTenantMismatchTest {

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void 请求头租户与key归属不一致时拒绝() throws Exception {
        AgentKeyService keyService = mock(AgentKeyService.class);
        AgentKeyService.AgentAuthResult auth = mock(AgentKeyService.AgentAuthResult.class);
        when(keyService.authenticate(anyString(), any())).thenReturn(auth);
        when(auth.isOk()).thenReturn(true);
        when(auth.getDenyCode()).thenReturn(1);

        AgentApiKeyDO key = new AgentApiKeyDO();
        key.setId(1L);
        key.setTenantId(1L);
        key.setRobotUserId(9L);
        key.setName("门店机器人");
        when(auth.getKey()).thenReturn(key);

        AgentGatewayService service = new AgentGatewayService(List.of());
        Field f = AgentGatewayService.class.getDeclaredField("agentKeyService");
        f.setAccessible(true);
        f.set(service, keyService);

        TenantContextHolder.setTenantId(2L);
        AgentInvokeReqVO req = new AgentInvokeReqVO();
        req.setToolName("kb.search");

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.invoke("sk-test", req, "127.0.0.1", 2L, new MockHttpServletRequest()));

        assertEquals(AGENT_GATEWAY_KEY_INVALID.getCode(), ex.getCode());
        // 审计记在 key 归属租户（1）下，结果码 1 = AUDIT_KEY_INVALID
        verify(keyService).writeAudit(eq(1L), eq(1L), eq("kb.search"), isNull(), isNull(),
                anyString(), eq(1), anyLong());
    }
}
