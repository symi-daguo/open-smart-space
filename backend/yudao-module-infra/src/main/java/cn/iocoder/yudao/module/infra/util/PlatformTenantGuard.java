package cn.iocoder.yudao.module.infra.util;

import cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 基础设施平台级接口守卫
 *
 * infra 的数据源配置、文件配置这些表没有 tenant_id，一旦租户管理员拿到对应权限点，
 * 就能读到 / 改到平台级连接串与存储密钥。所以只允许：
 *   1. tenant_id = 1（平台租户）的账号；
 *   2. 超级管理员角色。
 *
 * 与 yudao-module-system 里的 PlatformTenantGuard 保持同一套规则。
 * 这里没有直接复用那个类，是因为 system 依赖 infra，反向引用会形成循环依赖。
 */
@Component("infraPlatformTenantGuard") // 与 system 模块同名类区分，避免 Spring Bean 冲突
public class PlatformTenantGuard {

    /** 平台租户编号 */
    private static final Long PLATFORM_TENANT_ID = 1L;

    /** 超级管理员角色编码，见 yudao-module-system 的 RoleCodeEnum */
    private static final String SUPER_ADMIN_ROLE = "super_admin";

    @Resource
    private SecurityFrameworkService securityFrameworkService;

    public void assertPlatformTenant() {
        LoginUser user = SecurityFrameworkUtils.getLoginUser();
        if (user == null) {
            throw exception(GlobalErrorCodeConstants.UNAUTHORIZED);
        }
        if (PLATFORM_TENANT_ID.equals(user.getTenantId())) {
            return;
        }
        if (securityFrameworkService.hasAnyRoles(SUPER_ADMIN_ROLE)) {
            return;
        }
        throw exception(GlobalErrorCodeConstants.FORBIDDEN);
    }

}
