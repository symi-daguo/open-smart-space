package cn.iocoder.yudao.module.system.service.permission;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 个体授权快照的取值入口
 *
 * <h3>为什么单独一个 Bean，而不是各处自己注入 SPI</h3>
 * 需要用到个体授权的地方有两处：权限判定（{@link PermissionServiceImpl}）和登录时的菜单清单
 * （{@code AuthController#getPermissionInfo}）。两处都要处理「没有实现」「实现抛异常」两种情况，
 * 分散写很容易漏掉一处，漏掉的后果是登录页能进、进页面后按钮全没了。
 *
 * <h3>为什么用 ObjectProvider 而不是直接注入</h3>
 * 实现类在 saas 模块。如果哪天部署的是不含 saas 的精简服务，直接注入会让 system 模块启动失败；
 * ObjectProvider 在缺失时返回 null，退化成「没有个体授权」，权限体系照常按角色工作。
 *
 * <h3>为什么吞异常</h3>
 * 个体授权是叠加能力，不该成为权限体系的单点故障：{@code system_user_grant} 建表脚本没跑、
 * 数据库抖一下，都不应该让全租户的人立刻登录不了 / 所有接口 403。
 * 出错时按「只有角色授权」降级，并打 ERROR 日志。
 */
@Component
@Slf4j
public class UserGrantPermissionResolver {

    private final ObjectProvider<UserGrantPermissionSpi> userGrantSpiProvider;

    public UserGrantPermissionResolver(ObjectProvider<UserGrantPermissionSpi> userGrantSpiProvider) {
        this.userGrantSpiProvider = userGrantSpiProvider;
    }

    /**
     * 获得个体授权快照
     *
     * @param userId 员工编号
     * @return 快照；没有 SPI 实现或查询失败时返回 {@code null}（调用方按「无个体授权」处理）
     */
    public UserGrantPermissionSpi.PermissionSnapshot resolve(Long userId) {
        if (userId == null) {
            return null;
        }
        UserGrantPermissionSpi spi = userGrantSpiProvider.getIfAvailable();
        if (spi == null) {
            return null;
        }
        try {
            return spi.getPermissionSnapshot(userId);
        } catch (Exception ex) {
            log.error("[resolve][用户({}) 个体授权查询失败，本次按仅角色授权判定]", userId, ex);
            return null;
        }
    }

}
