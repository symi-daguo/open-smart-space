/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptTreeRespVO;
import cn.iocoder.yudao.module.saas.dal.mysql.system.DeptTreeMapper;
import cn.iocoder.yudao.module.saas.service.system.dto.DeptNodeDTO;
import cn.iocoder.yudao.module.saas.service.system.dto.DeptOverviewDTO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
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
import java.util.Set;

import static cn.iocoder.yudao.module.saas.enums.OrgTreeErrorCode.DEPT_NOT_IN_SCOPE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 对外部门树按当前用户数据范围裁剪的回归测试。
 *
 * <p>不连库、不起 Spring：登录人挂 10 号部门（非超管）。组织树 / 部门详情 / 下级 id
 * 都不得泄露范围外部门；超管全量口径不变（本类只覆盖非超管分支）。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DeptTreeScopeTest {

    private static final Long OWN_DEPT = 10L;
    private static final Long OTHER_DEPT = 20L;

    @Mock
    private DeptTreeMapper deptTreeMapper;
    @Mock
    private DeptMapper orgDeptMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;

    @InjectMocks
    private DeptTreeServiceImpl service;

    @BeforeEach
    void setUpSecurityContext() throws Exception {
        when(securityFrameworkService.hasAnyRoles(any())).thenReturn(false);
        Field f = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        f.setAccessible(true);
        f.set(null, securityFrameworkService);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Collections.emptySet());
        login(OWN_DEPT);
    }

    @AfterEach
    void tearDownSecurityContext() throws Exception {
        SecurityContextHolder.clearContext();
        Field f = DeptScopeUtils.class.getDeclaredField("securityFrameworkService");
        f.setAccessible(true);
        f.set(null, null);
        Field roles = DeptScopeUtils.class.getDeclaredField("selfScopeRoles");
        roles.setAccessible(true);
        roles.set(null, Collections.emptySet());
    }

    private void login(Long deptId) {
        LoginUser user = new LoginUser();
        user.setId(99L);
        if (deptId != null) {
            Map<String, String> info = new HashMap<>();
            info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(deptId));
            user.setInfo(info);
        }
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", Collections.emptyList()));
    }

    private static DeptNodeDTO node(Long id, Long parentId) {
        DeptNodeDTO n = new DeptNodeDTO();
        n.setId(id);
        n.setParentId(parentId);
        n.setName("部门-" + id);
        return n;
    }

    @Test
    @DisplayName("getDeptTree：范围外部门节点被裁剪，只返回本部门子树")
    void getDeptTree_filtersInvisible() {
        when(deptTreeMapper.selectNodeList()).thenReturn(List.of(node(OWN_DEPT, 0L), node(OTHER_DEPT, 0L)));

        List<DeptTreeRespVO> roots = service.getDeptTree();
        assertEquals(1, roots.size());
        assertEquals(OWN_DEPT, roots.get(0).getId());
        assertTrue(roots.stream().noneMatch(r -> Long.valueOf(OTHER_DEPT).equals(r.getId())));
    }

    @Test
    @DisplayName("getDeptDetail：范围外部门直读 → 抛 DEPT_NOT_IN_SCOPE")
    void getDeptDetail_crossDept_forbidden() {
        DeptDO other = new DeptDO();
        other.setId(OTHER_DEPT);
        when(orgDeptMapper.selectById(OTHER_DEPT)).thenReturn(other);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.getDeptDetail(OTHER_DEPT));
        assertEquals(DEPT_NOT_IN_SCOPE.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("getScopedDescendantIds：与可见集合取交集，范围外部门不泄露")
    void scopedDescendantIds_intersectsVisible() {
        when(deptTreeMapper.selectSelfAndDescendantIds(OWN_DEPT)).thenReturn(List.of(OWN_DEPT));
        when(deptTreeMapper.selectSelfAndDescendantIds(OTHER_DEPT)).thenReturn(List.of(OTHER_DEPT));

        Set<Long> mine = service.getScopedDescendantIds(OWN_DEPT);
        assertEquals(Set.of(OWN_DEPT), mine);

        Set<Long> other = service.getScopedDescendantIds(OTHER_DEPT);
        assertTrue(other.isEmpty(), "范围外部门的下级集合必须被裁剪为空");
    }

    @Test
    @DisplayName("getOverview：非超管走 selectOverviewScoped，不调全量 selectOverview")
    void overview_nonSuperAdmin_scoped() {
        DeptOverviewDTO dto = new DeptOverviewDTO();
        dto.setDeptCount(2L);
        dto.setUserCount(3L);
        when(deptTreeMapper.selectOverviewScoped(any())).thenReturn(dto);

        DeptOverviewRespVO vo = service.getOverview();
        assertEquals(2L, vo.getDeptCount());
        assertEquals(3L, vo.getUserCount());
        assertEquals(0L, vo.getUnassignedUserCount());
        verify(deptTreeMapper, never()).selectOverview();
    }

    @Test
    @DisplayName("getOverview：超管 ALL 走全量 selectOverview（口径不变）")
    void overview_superAdmin_unlimited() {
        when(securityFrameworkService.hasAnyRoles("super_admin")).thenReturn(true);
        DeptOverviewDTO dto = new DeptOverviewDTO();
        dto.setDeptCount(10L);
        dto.setUserCount(50L);
        dto.setUnassignedUserCount(2L);
        when(deptTreeMapper.selectOverview()).thenReturn(dto);

        DeptOverviewRespVO vo = service.getOverview();
        assertEquals(10L, vo.getDeptCount());
        assertEquals(50L, vo.getUserCount());
        assertEquals(2L, vo.getUnassignedUserCount());
        verify(deptTreeMapper, never()).selectOverviewScoped(any());
    }

    @Test
    @DisplayName("getOverview：未挂部门账号不触达全租户 selectOverview；未分配人数不下发")
    void overview_noDept_noFullTenantLeak() {
        login(null);

        DeptOverviewRespVO vo = service.getOverview();
        assertEquals(0L, vo.getUnassignedUserCount());
        verify(deptTreeMapper, never()).selectOverview();
    }
}
