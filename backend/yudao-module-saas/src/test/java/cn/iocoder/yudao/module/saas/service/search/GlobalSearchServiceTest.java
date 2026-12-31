/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.search;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectTaskDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.dal.mysql.search.CustomerSearchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.search.ProductSearchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.search.ProjectSearchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.search.ProjectTaskSearchMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.search.ReceptionSearchMapper;
import cn.iocoder.yudao.module.saas.controller.admin.search.vo.GlobalSearchItemVO;
import cn.iocoder.yudao.module.saas.controller.admin.search.vo.GlobalSearchRespVO;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 全局搜索服务单测：不连库、不起 Spring，覆盖关键词空白、limit 夹取、
 * 权限隔离、手机号脱敏与截断标记等纯逻辑。
 */
@ExtendWith(MockitoExtension.class)
class GlobalSearchServiceTest {

    private static final Long USER_ID = 99L;

    @Mock
    private CustomerSearchMapper customerSearchMapper;
    @Mock
    private ProductSearchMapper productSearchMapper;
    @Mock
    private ProjectSearchMapper projectSearchMapper;
    @Mock
    private ReceptionSearchMapper receptionSearchMapper;
    @Mock
    private ProjectTaskSearchMapper projectTaskSearchMapper;
    @Mock
    private PermissionApi permissionApi;

    @InjectMocks
    private GlobalSearchServiceImpl service;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser();
        user.setId(USER_ID);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
        // 默认：无任何业务权限；用例按需放开
        lenient().when(permissionApi.hasAnyPermissions(eq(USER_ID), anyString())).thenReturn(false);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void globalSearch_blankKeyword_returnsEmptyWithoutQuerying() {
        GlobalSearchRespVO resp = service.globalSearch("   ", null);

        assertTrue(resp.getItems().isEmpty());
        assertFalse(resp.getTruncated());
        verify(customerSearchMapper, never()).searchByKeyword(anyString(), org.mockito.ArgumentMatchers.anyInt());
        verify(productSearchMapper, never()).searchByKeyword(anyString(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void globalSearch_noPermission_returnsEmpty() {
        GlobalSearchRespVO resp = service.globalSearch("张", null);

        assertTrue(resp.getItems().isEmpty());
        verify(customerSearchMapper, never()).selectList(any());
        verify(projectSearchMapper, never()).selectList(any());
        verify(productSearchMapper, never()).selectList(any());
    }

    @Test
    void globalSearch_customerPermitted_masksPhoneAndBuildsRoute() {
        when(permissionApi.hasAnyPermissions(eq(USER_ID), eq("saas:customer:query"))).thenReturn(true);

        CustomerDO customer = new CustomerDO();
        customer.setId(1001L);
        customer.setName("张三");
        customer.setCustomerNo("KH0001");
        customer.setPhone("13800138000");
        customer.setDeptId(0L);
        when(customerSearchMapper.searchByKeyword(eq("张"), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(customer));

        GlobalSearchRespVO resp = service.globalSearch("张", null);

        assertEquals(1, resp.getItems().size());
        GlobalSearchItemVO item = resp.getItems().get(0);
        assertEquals("customer", item.getType());
        assertEquals("1001", item.getId());
        assertEquals("张三", item.getTitle());
        assertTrue(item.getSubtitle().contains("138****8000"));
        assertFalse(item.getSubtitle().contains("13800138000"), "原始手机号不得出参");
        assertEquals("/customer/customer?id=1001", item.getRoute());
    }

    @Test
    void globalSearch_limitIsClamped() {
        when(permissionApi.hasAnyPermissions(eq(USER_ID), eq("saas:customer:query"))).thenReturn(true);
        when(customerSearchMapper.searchByKeyword(anyString(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(Collections.emptyList());

        // null → 默认 10
        service.globalSearch("a", null);
        // 0 → 下限 1
        service.globalSearch("a", 0);
        // 99 → 上限 20
        service.globalSearch("a", 99);
        // -5 → 下限 1
        service.globalSearch("a", -5);

        ArgumentCaptor<Integer> captor = ArgumentCaptor.forClass(Integer.class);
        verify(customerSearchMapper, times(4)).searchByKeyword(anyString(), captor.capture());
        assertEquals(List.of(10, 1, 20, 1), captor.getAllValues());
    }

    @Test
    void globalSearch_hitsCap_markedTruncated() {
        when(permissionApi.hasAnyPermissions(eq(USER_ID), eq("saas:product:query"))).thenReturn(true);

        ProductDO product = new ProductDO();
        product.setId(2001L);
        product.setName("智能开关");
        product.setModel("SW-01");
        when(productSearchMapper.searchByKeyword(eq("开关"), org.mockito.ArgumentMatchers.eq(1)))
                .thenReturn(List.of(product));

        GlobalSearchRespVO resp = service.globalSearch("开关", 1);

        assertTrue(resp.getTruncated(), "单类结果触达上限应标记截断");
        assertEquals(1, resp.getItems().size());
        assertEquals("product", resp.getItems().get(0).getType());
        assertEquals("/product/product?id=2001", resp.getItems().get(0).getRoute());
    }

    @Test
    void maskPhone_variants() {
        assertEquals("138****8000", GlobalSearchServiceImpl.maskPhone("13800138000"));
        assertNull(GlobalSearchServiceImpl.maskPhone(null));
        assertNull(GlobalSearchServiceImpl.maskPhone("   "));
        assertEquals("123****", GlobalSearchServiceImpl.maskPhone("12345"));
        assertEquals("****", GlobalSearchServiceImpl.maskPhone("12"));
    }

    @Test
    void globalSearch_taskGroupedByProject() {
        when(permissionApi.hasAnyPermissions(eq(USER_ID), eq("saas:project:query"))).thenReturn(true);

        ProjectDO project = new ProjectDO();
        project.setId(3001L);
        project.setName("大锅小区 3-1801 全屋智能");
        project.setDeptId(0L);
        when(projectSearchMapper.searchByKeyword(anyString(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(project));
        when(projectSearchMapper.selectBatchIds(any()))
                .thenReturn(List.of(project));

        ProjectTaskDO task1 = new ProjectTaskDO();
        task1.setId(4001L);
        task1.setProjectId(3001L);
        task1.setStageName("管线敷设");
        task1.setAction("开工");
        ProjectTaskDO task2 = new ProjectTaskDO();
        task2.setId(4002L);
        task2.setProjectId(3001L);
        task2.setStageName("管线敷设");
        task2.setAction("完工");
        when(projectTaskSearchMapper.searchByKeyword(anyString(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(task1, task2));

        GlobalSearchRespVO resp = service.globalSearch("管线", null);

        // 项目一条 + 任务按项目归并一条
        assertEquals(2, resp.getItems().size());
        GlobalSearchItemVO taskItem = resp.getItems().stream()
                .filter(i -> "task".equals(i.getType())).findFirst().orElse(null);
        assertNotNull(taskItem);
        assertEquals("/project/list?overview=3001&tab=timeline", taskItem.getRoute());
        assertEquals("大锅小区 3-1801 全屋智能", taskItem.getSubtitle());
    }
}
