/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantBatchReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.GrantSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.InstanceGrantDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.HaInstanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.InstanceGrantMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.GRANT_DUPLICATE;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.GRANT_EXPIRE_INVALID;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.GRANT_LEVEL_INVALID;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.GRANT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.GRANT_PROJECT_NO_INSTANCE;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.GRANT_USER_REQUIRED;

/**
 * 实例授权 Service 实现
 *
 * 全模块只有这一个地方算「谁能看哪台 HA」，设备 / 场景 / 看板 / 实例都来调它。
 *
 * 三个决策值得记一下：
 *   1. 「配没配过授权」用**行数**判断，不看是否过期 —— 如果只在「有未过期授权」时才算配过，
 *      那么所有临时授权同时到期的那一刻，租户会突然从「受限」翻成「不限权」，
 *      等于授权到期反而放开了全量数据。这是最坏的一种失败方式。
 *   2. 「不限权」判定走 PermissionApi：**先看角色码**（super_admin / tenant_admin，不查菜单，
 *      对存量租户立即生效），再看 saas:iot:grant:manage-all 权限点（给运营主管这类角色）。
 *      权限体系的口径只应该有一处，本类不自己查角色表。
 *   3. 批量授权对已存在的 (实例, 账号) 做更新而不是报错，见方法注释。
 */
@Service
@Validated
public class InstanceGrantServiceImpl implements InstanceGrantService {

    /**
     * 允许看全部实例的权限点。
     *
     * 之所以留一个「manage-all」而不是只认管理员：有些客户会有「运营主管」这类角色，
     * 需要看全部实例但不应是超管。注意它必须先在 system_menu 里存在——
     * 框架的权限判定是严格模式（PermissionServiceImpl#hasAnyPermission：
     * 查不到对应 menu 行就直接 return false），凭空写的权限串永远命中不了。
     */
    private static final String PERM_GRANT_MANAGE_ALL = "saas:iot:grant:manage-all";

    /**
     * 角色码：与 system 模块 RoleCodeEnum 的取值一致。
     *
     * 这里写字面量而不是 import RoleCodeEnum：本模块跨模块只依赖 api.* 层，不引 enums.*。
     *
     * 为什么必须按「角色码」而不是「权限点」放行：
     *   1. 角色码判定不查 system_menu，对存量租户立即生效；
     *   2. 建租户时 system_role_menu 是套餐 menuIds 的一次性快照
     *      （TenantServiceImpl#createTenant → assignRoleMenu），
     *      之后新增的菜单行不会回溯授予 —— 只补菜单 SQL 救不了已有租户。
     */
    private static final String ROLE_TENANT_ADMIN = "tenant_admin";
    private static final String ROLE_SUPER_ADMIN = "super_admin";

    @Resource
    private InstanceGrantMapper grantMapper;
    @Resource
    private HaInstanceMapper haInstanceMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private PermissionApi permissionApi;

    // ==================== 授权管理 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createGrant(GrantSaveReqVO reqVO) {
        validateLevel(reqVO.getGrantLevel());
        validateExpireTime(reqVO.getExpireTime());
        if (reqVO.getUserId() == null) {
            throw exception(GRANT_USER_REQUIRED);
        }
        if (reqVO.getInstanceId() == null) {
            throw invalidParamException("请选择要授权的 HA 实例");
        }
        validateInstanceExists(reqVO.getInstanceId());
        // 已存在就直接报重复，让管理员去「修改」——
        // 这里不做「悄悄覆盖」，因为新建接口被点两次时覆盖会把别人调好的级别冲掉
        if (grantMapper.selectByInstanceIdAndUserId(reqVO.getInstanceId(), reqVO.getUserId()) != null) {
            throw exception(GRANT_DUPLICATE);
        }
        InstanceGrantDO grant = BeanUtils.toBean(reqVO, InstanceGrantDO.class);
        grant.setId(null);
        grantMapper.insert(grant);
        return grant.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateGrant(GrantSaveReqVO reqVO) {
        if (reqVO.getId() == null) {
            throw invalidParamException("缺少授权编号");
        }
        InstanceGrantDO old = grantMapper.selectById(reqVO.getId());
        if (old == null) {
            throw exception(GRANT_NOT_EXISTS);
        }
        validateLevel(reqVO.getGrantLevel());
        validateExpireTime(reqVO.getExpireTime());

        // instanceId / userId 允许不传 = 沿用原值。
        // 前端「行内改级别」和「编辑弹窗」都只提交级别与到期时间，
        // 若在这里要求必填，改一次级别就得先回查整行再拼一个完整 body。
        Long instanceId = reqVO.getInstanceId() != null ? reqVO.getInstanceId() : old.getInstanceId();
        Long userId = reqVO.getUserId() != null ? reqVO.getUserId() : old.getUserId();
        if (reqVO.getInstanceId() != null) {
            validateInstanceExists(reqVO.getInstanceId());
        }
        // 只有换人/换实例才可能撞唯一键；只改级别时不去查，少一次查询
        if (!Objects.equals(instanceId, old.getInstanceId()) || !Objects.equals(userId, old.getUserId())) {
            InstanceGrantDO conflict = grantMapper.selectByInstanceIdAndUserId(instanceId, userId);
            if (conflict != null && !Objects.equals(conflict.getId(), reqVO.getId())) {
                throw exception(GRANT_DUPLICATE);
            }
        }

        InstanceGrantDO updateObj = new InstanceGrantDO();
        updateObj.setInstanceId(instanceId);
        updateObj.setUserId(userId);
        updateObj.setGrantLevel(reqVO.getGrantLevel());
        LambdaUpdateWrapper<InstanceGrantDO> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(InstanceGrantDO::getId, reqVO.getId());
        // expire_time / remark 用 set 而不是靠实体字段：
        // MP 默认的 NOT_NULL 策略会把 null 字段从 SET 里剔掉，
        // 那样「把临时授权改成长期」就永远清不掉到期时间。
        wrapper.set(InstanceGrantDO::getExpireTime, reqVO.getExpireTime());
        wrapper.set(InstanceGrantDO::getRemark, reqVO.getRemark());
        grantMapper.update(updateObj, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteGrant(Long id) {
        if (grantMapper.selectById(id) == null) {
            throw exception(GRANT_NOT_EXISTS);
        }
        grantMapper.deleteById(id);
    }

    @Override
    public PageResult<GrantRespVO> getGrantPage(GrantPageReqVO reqVO) {
        PageResult<InstanceGrantDO> page = grantMapper.selectPage(reqVO);
        return new PageResult<>(buildRespList(page.getList()), page.getTotal());
    }

    @Override
    public List<GrantRespVO> getGrantListByInstance(Long instanceId) {
        if (instanceId == null) {
            return new ArrayList<>();
        }
        return buildRespList(grantMapper.selectListByInstanceId(instanceId));
    }

    @Override
    public List<GrantRespVO> getGrantListByUser(Long userId) {
        if (userId == null) {
            return new ArrayList<>();
        }
        return buildRespList(grantMapper.selectListByUserId(userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer batchGrant(GrantBatchReqVO reqVO) {
        if (CollUtil.isEmpty(reqVO.getUserIds())) {
            throw exception(GRANT_USER_REQUIRED);
        }
        validateLevel(reqVO.getGrantLevel());
        validateExpireTime(reqVO.getExpireTime());

        // 1. 算出要授的实例：项目展开 + 手选的实例，取并集
        Set<Long> instanceIds = new LinkedHashSet<>();
        if (reqVO.getProjectId() != null) {
            List<HaInstanceDO> instances = haInstanceMapper.selectList(new LambdaQueryWrapperX<HaInstanceDO>()
                    .eq(HaInstanceDO::getProjectId, reqVO.getProjectId()));
            if (CollUtil.isEmpty(instances)) {
                ProjectDO project = projectMapper.selectById(reqVO.getProjectId());
                throw exception(GRANT_PROJECT_NO_INSTANCE,
                        project != null ? project.getName() : String.valueOf(reqVO.getProjectId()));
            }
            instances.forEach(item -> instanceIds.add(item.getId()));
        }
        if (CollUtil.isNotEmpty(reqVO.getInstanceIds())) {
            // 前端多选清空时可能带出 null，先滤掉再查，否则 IN (null) 会把整条 SQL 变成空集
            reqVO.getInstanceIds().forEach(id -> {
                if (id != null) {
                    instanceIds.add(id);
                }
            });
        }
        if (instanceIds.isEmpty()) {
            throw invalidParamException("请至少选择一个 HA 实例，或指定项目");
        }
        // 手选的实例 id 可能来自别处（复制粘贴 / 过期页面），确认一下都存在，
        // 否则会插出一堆指向不存在实例的幽灵授权
        validateInstancesExist(instanceIds);

        // 2. 逐对写：已存在就改级别，不存在才插
        //    不能整批 insert —— 唯一索引 (tenant, instance, user) 会让整批回滚
        int affected = 0;
        for (Long instanceId : instanceIds) {
            for (Long userId : reqVO.getUserIds()) {
                if (userId == null) {
                    continue;
                }
                InstanceGrantDO exists = grantMapper.selectByInstanceIdAndUserId(instanceId, userId);
                if (exists == null) {
                    InstanceGrantDO grant = new InstanceGrantDO();
                    grant.setInstanceId(instanceId);
                    grant.setUserId(userId);
                    grant.setGrantLevel(reqVO.getGrantLevel());
                    grant.setExpireTime(reqVO.getExpireTime());
                    grant.setRemark(reqVO.getRemark());
                    grantMapper.insert(grant);
                } else {
                    InstanceGrantDO updateObj = new InstanceGrantDO();
                    updateObj.setGrantLevel(reqVO.getGrantLevel());
                    LambdaUpdateWrapper<InstanceGrantDO> wrapper = new LambdaUpdateWrapper<>();
                    wrapper.eq(InstanceGrantDO::getId, exists.getId());
                    wrapper.set(InstanceGrantDO::getExpireTime, reqVO.getExpireTime());
                    wrapper.set(InstanceGrantDO::getRemark, reqVO.getRemark());
                    grantMapper.update(updateObj, wrapper);
                }
                affected++;
            }
        }
        return affected;
    }

    @Override
    public GrantCheckRespVO check(Long instanceId) {
        GrantCheckRespVO resp = new GrantCheckRespVO();
        resp.setInstanceId(instanceId);
        resp.setCanView(false);
        resp.setCanControl(false);
        resp.setCanManage(false);
        resp.setUnrestricted(false);
        if (instanceId == null) {
            return resp;
        }
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        Set<Long> accessible = getAccessibleInstanceIds(userId);
        boolean unrestricted = accessible == null;
        boolean canView = unrestricted || (accessible != null && accessible.contains(instanceId));
        resp.setUnrestricted(unrestricted);
        resp.setCanView(canView);
        if (!canView) {
            return resp;
        }
        if (unrestricted) {
            // 不限权时按管理级返回：能看到的级别由角色权限点决定，不由授权表决定
            resp.setGrantLevel(LEVEL_MANAGE);
            resp.setCanControl(true);
            resp.setCanManage(true);
            return resp;
        }
        InstanceGrantDO grant = grantMapper.selectValidByInstanceIdAndUserId(instanceId, userId);
        if (grant != null) {
            resp.setGrantLevel(grant.getGrantLevel());
            resp.setCanControl(grant.getGrantLevel() != null && grant.getGrantLevel() >= LEVEL_CONTROL);
            resp.setCanManage(grant.getGrantLevel() != null && grant.getGrantLevel() >= LEVEL_MANAGE);
        }
        return resp;
    }

    // ==================== 权限判定 ====================

    @Override
    public Set<Long> getAccessibleInstanceIds(Long userId) {
        if (userId == null) {
            // 没登录 = 没有授权信息，按「什么都看不到」处理，而不是放开
            return Collections.emptySet();
        }
        // 态一：超管 / 有 manage-all 权限 → 不限权
        if (isUnrestrictedUser(userId)) {
            return null;
        }
        // 态二：该租户一条授权都没配过 → 不限权，沿用升级前的行为
        //       注意这里看的是「有没有行」，不是「有没有未过期的行」，原因见类注释
        if (grantMapper.selectCountAll() == 0) {
            return null;
        }
        // 态三：配过 → 只给这个账号未过期的实例；一条都没有就是空集合
        List<InstanceGrantDO> grants = grantMapper.selectValidListByUserId(userId);
        if (CollUtil.isEmpty(grants)) {
            return Collections.emptySet();
        }
        Set<Long> instanceIds = new HashSet<>();
        grants.forEach(item -> {
            if (item.getInstanceId() != null) {
                instanceIds.add(item.getInstanceId());
            }
        });
        return instanceIds;
    }

    @Override
    public boolean canAccess(Long userId, Long instanceId) {
        if (userId == null || instanceId == null) {
            return false;
        }
        Set<Long> accessible = getAccessibleInstanceIds(userId);
        return accessible == null || accessible.contains(instanceId);
    }

    @Override
    public boolean canControl(Long userId, Long instanceId) {
        if (userId == null || instanceId == null) {
            return false;
        }
        Set<Long> accessible = getAccessibleInstanceIds(userId);
        if (accessible == null) {
            // 不限权：能不能动手由角色权限点（saas:iot:device:control）决定
            return true;
        }
        if (!accessible.contains(instanceId)) {
            return false;
        }
        InstanceGrantDO grant = grantMapper.selectValidByInstanceIdAndUserId(instanceId, userId);
        if (grant == null || grant.getGrantLevel() == null) {
            // 能看但查不到级别（并发删除等极端情况）—— 按只有查看权处理
            return false;
        }
        return grant.getGrantLevel() >= LEVEL_CONTROL;
    }

    @Override
    public boolean canManage(Long userId, Long instanceId) {
        if (userId == null || instanceId == null) {
            return false;
        }
        Set<Long> accessible = getAccessibleInstanceIds(userId);
        if (accessible == null) {
            // 不限权：能不能改实例由角色权限点（saas:iot:instance:update 等）决定
            return true;
        }
        if (!accessible.contains(instanceId)) {
            return false;
        }
        InstanceGrantDO grant = grantMapper.selectValidByInstanceIdAndUserId(instanceId, userId);
        if (grant == null || grant.getGrantLevel() == null) {
            return false;
        }
        return grant.getGrantLevel() >= LEVEL_MANAGE;
    }

    /**
     * 不限权判定
     *
     * 两条路径，任一命中即可：
     *   1. 有 saas:iot:grant:manage-all 权限点（给「运营主管」这类需要看全量的非管理员角色，
     *      前提是这个菜单行已下发，见 PermissionServiceImpl 的严格模式）；
     *   2. 角色码是 super_admin / tenant_admin。
     *
     * 第 2 条是**租户管理员的活路**：新租户开通时的默认管理员只有 tenant_admin 角色
     * （不是 super_admin），一旦他给下属配了第一条实例授权，
     * 老实现（只认 *:*:* / manage-all）就判定为「受限」，于是他把自己锁死在
     * 「只能看被授的那一个实例」，而界面上又勾不到 manage-all 权限来救回来。
     *
     * 别用 "*:*:*" 兜底：框架是严格模式，system_menu 里没有这个 permission，
     * hasAnyPermissions 必然 false，那个参数从头到尾没起过作用。
     */
    private boolean isUnrestrictedUser(Long userId) {
        return permissionApi.hasAnyRoles(userId, ROLE_SUPER_ADMIN, ROLE_TENANT_ADMIN)
                || permissionApi.hasAnyPermissions(userId, PERM_GRANT_MANAGE_ALL);
    }

    // ==================== 校验 ====================

    private static void validateLevel(Integer grantLevel) {
        if (grantLevel == null
                || (grantLevel != LEVEL_VIEW && grantLevel != LEVEL_CONTROL && grantLevel != LEVEL_MANAGE)) {
            throw exception(GRANT_LEVEL_INVALID);
        }
    }

    private static void validateExpireTime(LocalDateTime expireTime) {
        // 允许为空（长期有效）；填了就必须晚于当前时间，
        // 否则建出来就是一条「已过期」的授权，管理员会以为是系统没生效
        if (expireTime != null && expireTime.isBefore(LocalDateTime.now())) {
            throw exception(GRANT_EXPIRE_INVALID);
        }
    }

    private void validateInstanceExists(Long instanceId) {
        if (instanceId == null || haInstanceMapper.selectById(instanceId) == null) {
            throw invalidParamException("HA 实例不存在，请刷新后重试");
        }
    }

    private void validateInstancesExist(Collection<Long> instanceIds) {
        List<HaInstanceDO> instances = haInstanceMapper.selectBatchIds(instanceIds);
        Set<Long> exists = new HashSet<>();
        if (CollUtil.isNotEmpty(instances)) {
            instances.forEach(item -> exists.add(item.getId()));
        }
        List<Long> missing = new ArrayList<>();
        instanceIds.forEach(id -> {
            if (!exists.contains(id)) {
                missing.add(id);
            }
        });
        if (!missing.isEmpty()) {
            throw invalidParamException("以下 HA 实例不存在或不属于当前租户：" + missing);
        }
    }

    // ==================== 组装 Response VO ====================

    /**
     * 把授权行补全成页面需要的形状：实例名、项目名、账号、姓名。
     *
     * 三个关联表都按 id 批量查一次，不做 N+1：
     * 授权列表一页 10 行、每行三个关联，逐行查就是 30 次往返。
     */
    private List<GrantRespVO> buildRespList(List<InstanceGrantDO> list) {
        if (CollUtil.isEmpty(list)) {
            return new ArrayList<>();
        }
        Set<Long> instanceIds = new HashSet<>();
        Set<Long> userIds = new HashSet<>();
        list.forEach(item -> {
            if (item.getInstanceId() != null) {
                instanceIds.add(item.getInstanceId());
            }
            if (item.getUserId() != null) {
                userIds.add(item.getUserId());
            }
        });

        Map<Long, HaInstanceDO> instanceMap = new HashMap<>();
        if (!instanceIds.isEmpty()) {
            List<HaInstanceDO> instances = haInstanceMapper.selectBatchIds(instanceIds);
            if (CollUtil.isNotEmpty(instances)) {
                instances.forEach(item -> instanceMap.put(item.getId(), item));
            }
        }
        Set<Long> projectIds = new HashSet<>();
        instanceMap.values().forEach(item -> {
            if (item.getProjectId() != null) {
                projectIds.add(item.getProjectId());
            }
        });
        Map<Long, ProjectDO> projectMap = new HashMap<>();
        if (!projectIds.isEmpty()) {
            List<ProjectDO> projects = projectMapper.selectBatchIds(projectIds);
            if (CollUtil.isNotEmpty(projects)) {
                projects.forEach(item -> projectMap.put(item.getId(), item));
            }
        }
        // 昵称走 Api（system 模块的对外口径），登录账号 Api 不返回，单独查一次
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            userMap = adminUserApi.getUserMap(userIds);
        }
        Map<Long, String> usernameMap = getUsernameMap(userIds);

        List<GrantRespVO> result = BeanUtils.toBean(list, GrantRespVO.class);
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < list.size(); i++) {
            InstanceGrantDO grant = list.get(i);
            GrantRespVO vo = result.get(i);

            HaInstanceDO instance = instanceMap.get(grant.getInstanceId());
            if (instance != null) {
                vo.setInstanceName(instance.getName());
                vo.setProjectId(instance.getProjectId());
                ProjectDO project = projectMap.get(instance.getProjectId());
                if (project != null) {
                    vo.setProjectName(project.getName());
                }
            }
            vo.setUserName(usernameMap.get(grant.getUserId()));
            AdminUserRespDTO user = userMap.get(grant.getUserId());
            if (user != null) {
                vo.setUserNickname(user.getNickname());
            }
            vo.setGrantLevelName(levelName(grant.getGrantLevel()));
            vo.setExpired(grant.getExpireTime() != null && grant.getExpireTime().isBefore(now));
        }
        return result;
    }

    /**
     * 账号 → 登录账号
     *
     * AdminUserRespDTO 没有 username 字段，只能直查 system_users；
     * 查不到（账号被物理删除等）就让 userName 为空，不要回退成昵称 —— 两者混用会让页面看着更乱。
     */
    private Map<Long, String> getUsernameMap(Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyMap();
        }
        Map<Long, String> result = new HashMap<>();
        List<Map<String, Object>> rows = grantMapper.selectUsernameList(userIds);
        if (CollUtil.isEmpty(rows)) {
            return result;
        }
        for (Map<String, Object> row : rows) {
            Object id = row.get("id");
            Object username = row.get("username");
            if (id instanceof Number) {
                result.put(((Number) id).longValue(), username == null ? null : username.toString());
            }
        }
        return result;
    }

    private static String levelName(Integer grantLevel) {
        if (grantLevel == null) {
            return null;
        }
        if (grantLevel == LEVEL_VIEW) {
            return "查看";
        }
        if (grantLevel == LEVEL_CONTROL) {
            return "控制";
        }
        if (grantLevel == LEVEL_MANAGE) {
            return "管理";
        }
        return "未知";
    }

}
