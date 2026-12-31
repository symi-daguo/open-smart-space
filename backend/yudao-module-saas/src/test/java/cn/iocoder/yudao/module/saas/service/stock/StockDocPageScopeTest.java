/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockProjectOutDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeDO;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockProjectOutMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockSaleOrderMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.stock.StockTakeMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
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

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 库存三单据列表分页范围回归测试（v1.1.2）：DEPT_SUB 按锚点部门子树收束；
 * SELF 按归属人收窄（selfOnly=true + ownerId=本人），不退化为整部门。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockDocPageScopeTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long SELF_USER = 99L;

    @Mock
    private StockSaleOrderMapper saleOrderMapper;
    @Mock
    private StockProjectOutMapper projectOutMapper;
    @Mock
    private StockTakeMapper takeMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @InjectMocks
    private StockSaleServiceImpl saleService;
    @InjectMocks
    private StockProjectOutServiceImpl outService;
    @InjectMocks
    private StockTakeServiceImpl takeService;

    @BeforeEach
    void setUp() throws Exception {
        when(securityFrameworkService.hasAnyRoles(any())).thenReturn(false);
        Field f = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        f.setAccessible(true);
        f.set(null, securityFrameworkService);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Collections.emptySet());
    }

    @AfterEach
    void tearDown() throws Exception {
        SecurityContextHolder.clearContext();
        Field f = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        f.setAccessible(true);
        f.set(null, null);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Collections.emptySet());
    }

    private void login(Long userId, Long deptId) {
        LoginUser user = new LoginUser();
        user.setId(userId);
        if (deptId != null) {
            Map<String, String> info = new HashMap<>();
            info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(deptId));
            user.setInfo(info);
        }
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
    }

    private void enableSelfScope() throws Exception {
        when(securityFrameworkService.hasAnyRoles("sales")).thenReturn(true);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Collections.singleton("sales"));
    }

    @Test
    @DisplayName("DEPT_SUB：销售单分页按本部门子树收束（deptIds=[10]，非 SELF）")
    void saleOrderPage_deptSub_scoped() {
        login(SELF_USER, OWN_DEPT);
        when(saleOrderMapper.selectPage(any(), any(), any(), eq(false)))
                .thenReturn(new PageResult<StockSaleOrderDO>(Collections.emptyList(), 0L));

        saleService.getSaleOrderPage(new StockSaleOrderPageReqVO());
        verify(saleOrderMapper).selectPage(any(), eq(List.of(OWN_DEPT)), isNull(), eq(false));
    }

    @Test
    @DisplayName("DEPT_SUB：项目出货单分页按本部门子树收束")
    void projectOutPage_deptSub_scoped() {
        login(SELF_USER, OWN_DEPT);
        when(projectOutMapper.selectPage(any(), any(), any(), eq(false)))
                .thenReturn(new PageResult<StockProjectOutDO>(Collections.emptyList(), 0L));

        outService.getProjectOutPage(new StockProjectOutPageReqVO());
        verify(projectOutMapper).selectPage(any(), eq(List.of(OWN_DEPT)), isNull(), eq(false));
    }

    @Test
    @DisplayName("DEPT_SUB：盘点单分页按仓库锚点部门子树收束")
    void takePage_deptSub_scoped() {
        login(SELF_USER, OWN_DEPT);
        when(takeMapper.selectPage(any(), any(), any(), eq(false)))
                .thenReturn(new PageResult<StockTakeDO>(Collections.emptyList(), 0L));

        takeService.getTakePage(new StockTakePageReqVO());
        verify(takeMapper).selectPage(any(), eq(List.of(OWN_DEPT)), isNull(), eq(false));
    }

    @Test
    @DisplayName("SELF：销售单分页按业务员收窄（selfOnly=true + ownerId=本人，deptIds=null）")
    void saleOrderPage_self_narrowByOwner() throws Exception {
        enableSelfScope();
        login(SELF_USER, OWN_DEPT);
        when(saleOrderMapper.selectPage(any(), isNull(), eq(SELF_USER), eq(true)))
                .thenReturn(new PageResult<StockSaleOrderDO>(Collections.emptyList(), 0L));

        saleService.getSaleOrderPage(new StockSaleOrderPageReqVO());
        verify(saleOrderMapper).selectPage(any(), isNull(), eq(SELF_USER), eq(true));
    }

    @Test
    @DisplayName("SELF：出货单分页按经办人收窄")
    void projectOutPage_self_narrowByOwner() throws Exception {
        enableSelfScope();
        login(SELF_USER, OWN_DEPT);
        when(projectOutMapper.selectPage(any(), isNull(), eq(SELF_USER), eq(true)))
                .thenReturn(new PageResult<StockProjectOutDO>(Collections.emptyList(), 0L));

        outService.getProjectOutPage(new StockProjectOutPageReqVO());
        verify(projectOutMapper).selectPage(any(), isNull(), eq(SELF_USER), eq(true));
    }

    @Test
    @DisplayName("SELF：盘点单分页按经办人收窄")
    void takePage_self_narrowByOwner() throws Exception {
        enableSelfScope();
        login(SELF_USER, OWN_DEPT);
        when(takeMapper.selectPage(any(), isNull(), eq(SELF_USER), eq(true)))
                .thenReturn(new PageResult<StockTakeDO>(Collections.emptyList(), 0L));

        takeService.getTakePage(new StockTakePageReqVO());
        verify(takeMapper).selectPage(any(), isNull(), eq(SELF_USER), eq(true));
    }
}
