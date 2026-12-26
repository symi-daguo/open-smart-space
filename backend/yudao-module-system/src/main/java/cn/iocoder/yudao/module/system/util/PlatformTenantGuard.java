package cn.iocoder.yudao.module.system.util;

import cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 平台级接口守卫
 *
 * 租户 / 菜单 / 基础设施配置这些表没有 tenant_id，一旦租户管理员拿到对应权限点，
 * 就能跨租户操作平台数据。所以这些 Controller 只允许：
 *   1. tenant_id = 1（平台租户）的账号；
 *   2. 超级管理员角色（super_admin）。
 *
 * 权限点（@PreAuthorize）解决「能不能做」，这里补的是「是不是平台的人才能做」。
 */
@Component
public class PlatformTenantGuard {

    /** 平台租户编号 */
    private static final Long PLATFORM_TENANT_ID = 1L;

    @Resource
    private PermissionApi permissionApi;

    public void assertPlatformTenant() {
        LoginUser user = SecurityFrameworkUtils.getLoginUser();
        if (user == null) {
            throw exception(GlobalErrorCodeConstants.UNAUTHORIZED);
        }
        if (PLATFORM_TENANT_ID.equals(user.getTenantId())) {
            return;
        }
        if (permissionApi.hasAnyRoles(user.getId(), RoleCodeEnum.SUPER_ADMIN.getCode())) {
            return;
        }
        throw exception(GlobalErrorCodeConstants.FORBIDDEN);
    }

}
