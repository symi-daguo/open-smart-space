/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentInvokeReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentGatewayService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 网关缺 tenant-id 的回归：必须返回明确的 400 业务错误，不能把空租户上下文交给 Service 触发 500。
 */
public class AgentGatewayTenantGuardTest {

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void 缺租户标识返回400并落畸形请求审计() throws Exception {
        AgentGatewayService service = mock(AgentGatewayService.class);
        AgentGatewayController controller = new AgentGatewayController();
        Field f = AgentGatewayController.class.getDeclaredField("agentGatewayService");
        f.setAccessible(true);
        f.set(controller, service);

        TenantContextHolder.clear();
        AgentInvokeReqVO req = new AgentInvokeReqVO();
        req.setToolName("kb.search");

        CommonResult<?> result = controller.invoke(null, null, req, new MockHttpServletRequest());

        assertEquals(400, result.getCode());
        assertNotNull(result.getMsg());
        assertTrue(result.getMsg().contains("tenant-id"));
        verify(service).auditMalformedRequest(eq(null), eq(null), anyString(), eq("MissingTenantId"));
        verify(service, never()).invoke(any(), any(), anyString(), any(), any());
    }
}
