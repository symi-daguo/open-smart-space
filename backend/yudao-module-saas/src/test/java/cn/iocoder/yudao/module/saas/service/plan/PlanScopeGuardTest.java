/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * 方案（含客户 PII / 报价）直链读取的部门归属校验回归测试。
 *
 * <p>不连库、不起 Spring：登录人挂 10 号部门；跨门店 / 空部门方案详情、成本分析
 * 一律走业务错误码 {@code PLAN_NO_PERMISSION}，同部门放行。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanScopeGuardTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private PlanMapper planMapper;
    @Mock
    private PlanItemMapper planItemMapper;
    @Mock
    private CustomerMapper customerMapper;
    @Mock
    private PlanConfigService planConfigService;

    @InjectMocks
    private PlanService service;

    @BeforeEach
    void setUpSecurityContext() {
        LoginUser user = new LoginUser();
        user.setId(99L);
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(OWN_DEPT));
        user.setInfo(info);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
        when(planItemMapper.selectListByPlanId(anyLong())).thenReturn(List.of());
        when(planConfigService.isCostVisible()).thenReturn(true);
    }

    @AfterEach
    void tearDownSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static PlanDO plan(Long id, Long deptId) {
        PlanDO p = new PlanDO();
        p.setId(id);
        p.setDeptId(deptId);
        p.setName("方案-" + id);
        return p;
    }

    @Test
    @DisplayName("getPlanDetail：跨门店方案直链读取 → 抛 PLAN_NO_PERMISSION，不返回报价/PII")
    void getPlanDetail_crossDept_forbidden() {
        when(planMapper.selectById(201L)).thenReturn(plan(201L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getPlanDetail(201L));
        assertEquals(PLAN_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("getPlanDetail：空部门历史方案 → 非超管拒绝")
    void getPlanDetail_nullDept_forbidden() {
        when(planMapper.selectById(301L)).thenReturn(plan(301L, null));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getPlanDetail(301L));
        assertEquals(PLAN_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("getPlanCost：跨门店成本分析直读 → 抛 PLAN_NO_PERMISSION")
    void getPlanCost_crossDept_forbidden() {
        when(planMapper.selectById(202L)).thenReturn(plan(202L, OTHER_DEPT));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getPlanCost(202L));
        assertEquals(PLAN_NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("getPlanCost：同部门方案正常返回，不削弱原有读取行为")
    void getPlanCost_sameDept_allowed() {
        when(planMapper.selectById(101L)).thenReturn(plan(101L, OWN_DEPT));

        var vo = service.getPlanCost(101L);
        assertEquals(101L, vo.getPlanId());
    }
}
