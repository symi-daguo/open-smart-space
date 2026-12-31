/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 组织树展开是数据范围计算的底座，不能被框架 DeptDataPermissionRule 再次裁剪。
 *
 * <p>非超管账号在框架部门规则下查询 system_dept 只能看到本部门；若递归下级查询
 * 仍开启数据权限，DeptScopeUtils 永远算不出下级，工作台/列表/搜索会静默少数据。</p>
 */
class DeptTreeServiceImplPermissionTest {

    @Test
    @DisplayName("getDescendantIds 显式关闭框架数据权限，保证能展开本部门及下级")
    void getDescendantIds_disablesFrameworkDataPermission() throws Exception {
        var method = DeptTreeServiceImpl.class.getMethod("getDescendantIds", Long.class);
        DataPermission permission = method.getAnnotation(DataPermission.class);
        assertNotNull(permission, "getDescendantIds 必须标注 @DataPermission(enable=false)");
        assertFalse(permission.enable(), "组织树展开必须绕过框架部门规则");
    }
}