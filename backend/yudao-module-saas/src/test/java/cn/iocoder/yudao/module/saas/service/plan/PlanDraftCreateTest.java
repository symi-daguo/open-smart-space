/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanRoomMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_CUSTOMER_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 方案草稿创建：只落主表与占位房间，不建产品明细，不冻结报价。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlanDraftCreateTest {

    @Mock private PlanMapper planMapper;
    @Mock private PlanRoomMapper planRoomMapper;
    @Mock private PlanItemMapper planItemMapper;
    @Mock private CustomerMapper customerMapper;

    @InjectMocks private PlanService planService;

    private void stubInsertId() {
        when(customerMapper.selectById(33L)).thenReturn(new CustomerDO());
        when(planMapper.selectLastByPlanNoPrefix(anyString())).thenReturn(null);
        when(planMapper.insert(any(PlanDO.class))).thenAnswer(inv -> {
            PlanDO p = inv.getArgument(0);
            p.setId(500L);
            return 1;
        });
        when(planRoomMapper.insert(any(PlanRoomDO.class))).thenReturn(1);
    }

    @Test
    @DisplayName("草稿状态=1、金额=0、折扣=1.00，仅按解析出的房间建占位行，不写产品明细")
    void createDraftPlanOnlyMainAndRooms() {
        stubInsertId();

        PlanDO plan = planService.createDraftPlan(33L, 10L, "演示项目", "演示客户 · 演示项目 · 需求确认方案草稿",
                "来源：接待需求确认单（已确认）\n风格偏好：现代极简", List.of("客厅", "主卧"));

        assertEquals(33L, plan.getCustomerId());
        assertEquals(10L, plan.getDeptId());
        assertEquals(1, plan.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(plan.getTotalAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(plan.getFinalAmount()));
        assertEquals(0, new BigDecimal("1.00").compareTo(plan.getDiscount()));
        assertEquals(Boolean.FALSE, plan.getIsTemplate());
        assertTrue(plan.getPlanNo().matches("FA\\d{8}\\d{5}"));
        assertEquals("演示客户 · 演示项目 · 需求确认方案草稿", plan.getName());
        assertTrue(plan.getDescription().contains("风格偏好：现代极简"));

        ArgumentCaptor<PlanRoomDO> roomCaptor = ArgumentCaptor.forClass(PlanRoomDO.class);
        verify(planRoomMapper, times(2)).insert(roomCaptor.capture());
        assertEquals(List.of("客厅", "主卧"), roomCaptor.getAllValues().stream().map(PlanRoomDO::getName).toList());
        assertEquals(500L, roomCaptor.getAllValues().get(0).getPlanId());
        verify(planItemMapper, never()).insert(any(PlanItemDO.class));
    }

    @Test
    @DisplayName("房间为空时只创建主表草稿，不编造产品明细")
    void createDraftPlanWithoutRooms() {
        stubInsertId();

        PlanDO plan = planService.createDraftPlan(33L, 10L, null, "演示客户 · 需求确认方案草稿", "说明", List.of());

        assertEquals(500L, plan.getId());
        verify(planRoomMapper, never()).insert(any(PlanRoomDO.class));
        verify(planItemMapper, never()).insert(any(PlanItemDO.class));
    }

    @Test
    @DisplayName("客户不存在 → PLAN_CUSTOMER_NOT_EXISTS")
    void createDraftPlanCustomerMissing() {
        when(customerMapper.selectById(33L)).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> planService.createDraftPlan(33L, 10L, null, "草稿", "说明", List.of()));
        assertEquals(PLAN_CUSTOMER_NOT_EXISTS.getCode(), ex.getCode());
    }
}