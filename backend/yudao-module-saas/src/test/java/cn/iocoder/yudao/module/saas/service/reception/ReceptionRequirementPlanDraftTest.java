/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.reception;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.RequirementPlanDraftRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.RequirementSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.RequirementDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.ReceptionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.ReceptionTranscriptMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.RequirementMapper;
import cn.iocoder.yudao.module.saas.service.plan.PlanService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 需求确认单 → 方案设计器草稿联动单测（不连库）：
 * 未确认拒绝、权限不足拒绝、客户/需求不存在拒绝、重复调用幂等、草稿删除 force 重建、
 * 跨门店/客户不匹配拒绝、保存需求单不覆盖 plan_id。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReceptionRequirementPlanDraftTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;
    private static final Long REQ_ID = 11L;
    private static final Long REC_ID = 22L;
    private static final Long CUSTOMER_ID = 33L;

    @Mock private RequirementMapper requirementMapper;
    @Mock private ReceptionMapper receptionMapper;
    @Mock private ReceptionTranscriptMapper transcriptMapper;
    @Mock private CustomerMapper customerMapper;
    @Mock private PlanMapper planMapper;
    @Mock private PlanService planService;
    @Mock private SecurityFrameworkService securityFrameworkService;
    @Mock private PlatformTransactionManager transactionManager;

    @InjectMocks private ReceptionServiceImpl service;

    @BeforeEach
    void setUp() throws Exception {
        when(securityFrameworkService.hasAnyRoles(any())).thenReturn(false);
        when(securityFrameworkService.hasPermission(anyString())).thenReturn(true);
        setStatic("securityFrameworkService", securityFrameworkService);
        setStatic("deptTreeService", null);
        setStatic("scopeCache", null);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Collections.emptySet());
        login();
    }

    @AfterEach
    void tearDown() throws Exception {
        SecurityContextHolder.clearContext();
        setStatic("securityFrameworkService", null);
        setStatic("deptTreeService", null);
        setStatic("scopeCache", null);
    }

    private static void setStatic(String name, Object value) throws Exception {
        Field f = DeptScopeUtils.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(null, value);
    }

    private void login() {
        LoginUser user = new LoginUser();
        user.setId(99L);
        Map<String, String> info = new HashMap<>();
        info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(OWN_DEPT));
        user.setInfo(info);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
    }

    private static RequirementDO requirement(Long id, Long receptionId, Long customerId, int confirmStatus, Long planId) {
        RequirementDO req = new RequirementDO();
        req.setId(id);
        req.setReceptionId(receptionId);
        req.setCustomerId(customerId);
        req.setPlanId(planId);
        req.setConfirmStatus(confirmStatus);
        req.setHouseType("三室两厅一卫");
        req.setRooms("客厅 / 主卧 / 待定");
        req.setAreaSqm(new BigDecimal("120.5"));
        req.setStylePref("现代极简");
        req.setSmartFocus("灯光 / 遮阳");
        req.setPainPoints("旧房布线乱");
        req.setMustHave("稳定离线可用");
        req.setExcludeItems("不要复杂面板");
        req.setBudgetMin(new BigDecimal("50000"));
        req.setBudgetMax(new BigDecimal("80000"));
        req.setTimeline("入住前完成联调");
        req.setDecisionMaker("演示决策人");
        req.setDecisionRole("业主");
        req.setRemark("演示需求备注");
        return req;
    }

    private static ReceptionDO reception(Long id, Long customerId, Long deptId, int status) {
        ReceptionDO rec = new ReceptionDO();
        rec.setId(id);
        rec.setCustomerId(customerId);
        rec.setDeptId(deptId);
        rec.setStatus(status);
        rec.setCustomerName("演示客户");
        rec.setReceptionNo("RC-DEMO");
        return rec;
    }

    private static CustomerDO customer(Long id, Long deptId, String name) {
        CustomerDO c = new CustomerDO();
        c.setId(id);
        c.setDeptId(deptId);
        c.setName(name);
        return c;
    }

    private static PlanDO plan(Long id, Long customerId, Long deptId, String name, int status) {
        PlanDO p = new PlanDO();
        p.setId(id);
        p.setCustomerId(customerId);
        p.setDeptId(deptId);
        p.setName(name);
        p.setPlanNo("FA2026122800001");
        p.setStatus(status);
        return p;
    }

    private void stubConfirmed(RequirementDO req, ReceptionDO rec) {
        when(requirementMapper.selectByIdForUpdate(req.getId())).thenReturn(req);
        when(receptionMapper.selectById(rec.getId())).thenReturn(rec);
        when(customerMapper.selectById(CUSTOMER_ID)).thenReturn(customer(CUSTOMER_ID, OWN_DEPT, "演示客户"));
    }

    @Test
    @DisplayName("需求不存在 → REQUIREMENT_NOT_EXISTS")
    void requirementMissing() {
        when(requirementMapper.selectByIdForUpdate(REQ_ID)).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.generatePlanDraft(REQ_ID, false));
        assertEquals(REQUIREMENT_NOT_EXISTS.getCode(), ex.getCode());
        verify(planService, never()).createDraftPlan(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("需求未确认（草稿/作废）→ REQUIREMENT_NOT_CONFIRMED，不能建草稿")
    void requirementNotConfirmedRejected() {
        RequirementDO req = requirement(REQ_ID, null, CUSTOMER_ID, 0, null);
        when(requirementMapper.selectByIdForUpdate(REQ_ID)).thenReturn(req);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.generatePlanDraft(REQ_ID, false));
        assertEquals(REQUIREMENT_NOT_CONFIRMED.getCode(), ex.getCode());
        verify(planService, never()).createDraftPlan(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("权限不足（缺方案创建权限）→ AccessDeniedException，且不读取需求单")
    void permissionDeniedRejected() {
        when(securityFrameworkService.hasPermission("saas:plan:create")).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.generatePlanDraft(REQ_ID, false));
        verify(requirementMapper, never()).selectByIdForUpdate(any());
    }

    @Test
    @DisplayName("需求关联客户不存在 → CUSTOMER_NOT_EXISTS")
    void customerMissingRejected() {
        RequirementDO req = requirement(REQ_ID, REC_ID, CUSTOMER_ID, 1, null);
        ReceptionDO rec = reception(REC_ID, CUSTOMER_ID, OWN_DEPT, 1);
        when(requirementMapper.selectByIdForUpdate(REQ_ID)).thenReturn(req);
        when(receptionMapper.selectById(REC_ID)).thenReturn(rec);
        when(customerMapper.selectById(CUSTOMER_ID)).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.generatePlanDraft(REQ_ID, false));
        assertEquals(CUSTOMER_NOT_EXISTS.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("生成草稿：读取已确认字段写方案说明、解析占位房间、推进接待为已转方案；重复调用复用同一草稿")
    void createThenRepeatIsIdempotent() {
        RequirementDO req = requirement(REQ_ID, REC_ID, CUSTOMER_ID, 1, null);
        ReceptionDO rec = reception(REC_ID, CUSTOMER_ID, OWN_DEPT, 1);
        stubConfirmed(req, rec);

        PlanDO created = plan(88L, CUSTOMER_ID, OWN_DEPT, "演示客户 · 需求确认方案草稿", 1);
        when(planService.createDraftPlan(any(), any(), any(), any(), any(), any())).thenReturn(created);
        when(planMapper.selectById(88L)).thenReturn(created);
        // 模拟真实落库后的回写，第二次调用应读到 planId 并复用
        when(requirementMapper.updateById(any(RequirementDO.class))).thenAnswer(inv -> {
            RequirementDO patch = inv.getArgument(0);
            if (patch.getPlanId() != null) req.setPlanId(patch.getPlanId());
            if (patch.getCustomerId() != null) req.setCustomerId(patch.getCustomerId());
            return 1;
        });
        when(receptionMapper.updateById(any(ReceptionDO.class))).thenAnswer(inv -> {
            ReceptionDO patch = inv.getArgument(0);
            if (patch.getStatus() != null) rec.setStatus(patch.getStatus());
            if (patch.getCustomerId() != null) rec.setCustomerId(patch.getCustomerId());
            return 1;
        });

        RequirementPlanDraftRespVO first = service.generatePlanDraft(REQ_ID, false);
        assertEquals(88L, first.getPlanId());
        assertEquals("FA2026122800001", first.getPlanNo());
        assertEquals(Boolean.FALSE, first.getReused());
        assertEquals(1, first.getPlanStatus());
        assertEquals(2, first.getReceptionStatus());
        assertEquals("已转方案", first.getReceptionStatusLabel());
        assertEquals(CUSTOMER_ID, first.getCustomerId());
        assertEquals(REQ_ID, first.getRequirementId());
        assertEquals(REC_ID, first.getReceptionId());

        ArgumentCaptor<String> nameCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> descCaptor = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> roomsCaptor = ArgumentCaptor.forClass(List.class);
        verify(planService).createDraftPlan(eq(CUSTOMER_ID), eq(OWN_DEPT), isNull(),
                nameCaptor.capture(), descCaptor.capture(), roomsCaptor.capture());
        assertEquals("演示客户 · 需求确认方案草稿", nameCaptor.getValue());
        String desc = descCaptor.getValue();
        assertTrue(desc.contains("风格偏好：现代极简"));
        assertTrue(desc.contains("智能重点：灯光 / 遮阳"));
        assertTrue(desc.contains("客户痛点：旧房布线乱"));
        assertTrue(desc.contains("必备项：稳定离线可用"));
        assertTrue(desc.contains("排除项：不要复杂面板"));
        assertTrue(desc.contains("预算：50000 ~ 80000"));
        assertTrue(desc.contains("时间计划：入住前完成联调"));
        assertTrue(desc.contains("房间清单：客厅 / 主卧 / 待定"));
        assertFalse(desc.contains("手机号"));
        assertEquals(List.of("客厅", "主卧"), roomsCaptor.getValue());

        RequirementDO reqUpdated = req;
        assertEquals(88L, reqUpdated.getPlanId());
        ArgumentCaptor<RequirementDO> reqPatchCaptor = ArgumentCaptor.forClass(RequirementDO.class);
        verify(requirementMapper).updateById(reqPatchCaptor.capture());
        assertEquals(88L, reqPatchCaptor.getValue().getPlanId());
        ArgumentCaptor<ReceptionDO> recPatchCaptor = ArgumentCaptor.forClass(ReceptionDO.class);
        verify(receptionMapper).updateById(recPatchCaptor.capture());
        assertEquals(2, recPatchCaptor.getValue().getStatus());

        // 第二次点击：复用同一 planId，不重复建方案
        RequirementPlanDraftRespVO second = service.generatePlanDraft(REQ_ID, false);
        assertEquals(88L, second.getPlanId());
        assertEquals(Boolean.TRUE, second.getReused());
        verify(planService, times(1)).createDraftPlan(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("关联草稿已删除：force=false 拒绝并提示；force=true 才重建并回写新 planId")
    void deletedDraftRequiresForce() {
        RequirementDO req = requirement(REQ_ID, REC_ID, CUSTOMER_ID, 1, 77L);
        req.setRooms(null);
        req.setHouseType("三室两厅一卫");
        ReceptionDO rec = reception(REC_ID, CUSTOMER_ID, OWN_DEPT, 1);
        stubConfirmed(req, rec);
        when(planMapper.selectById(77L)).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.generatePlanDraft(REQ_ID, false));
        assertEquals(REQUIREMENT_PLAN_DRAFT_DELETED.getCode(), ex.getCode());
        verify(planService, never()).createDraftPlan(any(), any(), any(), any(), any(), any());

        PlanDO recreated = plan(99L, CUSTOMER_ID, OWN_DEPT, "演示客户 · 需求确认方案草稿", 1);
        when(planService.createDraftPlan(any(), any(), any(), any(), any(), any())).thenReturn(recreated);
        RequirementPlanDraftRespVO resp = service.generatePlanDraft(REQ_ID, true);
        assertEquals(99L, resp.getPlanId());
        assertEquals(Boolean.FALSE, resp.getReused());
        ArgumentCaptor<RequirementDO> patchCaptor = ArgumentCaptor.forClass(RequirementDO.class);
        verify(requirementMapper).updateById(patchCaptor.capture());
        assertEquals(99L, patchCaptor.getValue().getPlanId());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> roomsCaptor = ArgumentCaptor.forClass(List.class);
        verify(planService).createDraftPlan(eq(CUSTOMER_ID), eq(OWN_DEPT), isNull(), anyString(), anyString(), roomsCaptor.capture());
        assertTrue(roomsCaptor.getValue().containsAll(List.of("主卧", "客厅", "卫生间")));
    }

    @Test
    @DisplayName("跨门店接待 / 关联客户不一致 / 既有方案跨门店或客户不匹配 → 拒绝")
    void scopeAndCustomerGuards() {
        // 跨门店接待
        RequirementDO req = requirement(REQ_ID, REC_ID, CUSTOMER_ID, 1, null);
        ReceptionDO otherStore = reception(REC_ID, CUSTOMER_ID, OTHER_DEPT, 1);
        when(requirementMapper.selectByIdForUpdate(REQ_ID)).thenReturn(req);
        when(receptionMapper.selectById(REC_ID)).thenReturn(otherStore);
        assertThrows(ServiceException.class, () -> service.generatePlanDraft(REQ_ID, false));
        verify(planService, never()).createDraftPlan(any(), any(), any(), any(), any(), any());

        // 需求与接待客户不一致
        when(receptionMapper.selectById(REC_ID)).thenReturn(reception(REC_ID, 44L, OWN_DEPT, 1));
        ServiceException mismatch = assertThrows(ServiceException.class, () -> service.generatePlanDraft(REQ_ID, false));
        assertTrue(mismatch.getMessage().contains("客户不一致"));

        // 既有方案属于其他门店
        RequirementDO linkedReq = requirement(REQ_ID, REC_ID, CUSTOMER_ID, 1, 50L);
        ReceptionDO rec = reception(REC_ID, CUSTOMER_ID, OWN_DEPT, 1);
        stubConfirmed(linkedReq, rec);
        when(planMapper.selectById(50L)).thenReturn(plan(50L, CUSTOMER_ID, OTHER_DEPT, "旧草稿", 1));
        ServiceException cross = assertThrows(ServiceException.class, () -> service.generatePlanDraft(REQ_ID, false));
        assertEquals(PLAN_NO_PERMISSION.getCode(), cross.getCode());

        // 既有方案属于其他客户
        when(planMapper.selectById(50L)).thenReturn(plan(50L, 44L, OWN_DEPT, "旧草稿", 1));
        ServiceException wrongCustomer = assertThrows(ServiceException.class, () -> service.generatePlanDraft(REQ_ID, false));
        assertTrue(wrongCustomer.getMessage().contains("不匹配"));
    }

    @Test
    @DisplayName("保存需求确认单不会覆盖已关联的 plan_id")
    void saveRequirementKeepsPlanId() {
        RequirementDO existing = requirement(55L, REC_ID, CUSTOMER_ID, 1, 50L);
        ReceptionDO rec = reception(REC_ID, CUSTOMER_ID, OWN_DEPT, 1);
        when(receptionMapper.selectById(REC_ID)).thenReturn(rec);
        when(requirementMapper.selectByReceptionId(REC_ID)).thenReturn(existing);

        RequirementSaveReqVO reqVO = new RequirementSaveReqVO();
        reqVO.setId(55L);
        reqVO.setReceptionId(REC_ID);
        reqVO.setConfirmStatus(1);
        reqVO.setStylePref("现代极简");
        service.saveRequirement(reqVO);

        ArgumentCaptor<RequirementDO> captor = ArgumentCaptor.forClass(RequirementDO.class);
        verify(requirementMapper).updateById(captor.capture());
        assertEquals(50L, captor.getValue().getPlanId());
        assertEquals(55L, captor.getValue().getId());
    }
}