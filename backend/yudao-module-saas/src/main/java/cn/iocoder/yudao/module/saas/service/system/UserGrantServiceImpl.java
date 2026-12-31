/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.UserGrantRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.UserGrantSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.system.UserGrantDO;
import cn.iocoder.yudao.module.saas.dal.mysql.system.UserGrantMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.dal.mysql.permission.MenuMapper;
import cn.iocoder.yudao.module.system.enums.permission.MenuTypeEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.saas.enums.UserGrantErrorCode.USER_GRANT_EXPIRE_INVALID;
import static cn.iocoder.yudao.module.saas.enums.UserGrantErrorCode.USER_GRANT_MENU_EMPTY;
import static cn.iocoder.yudao.module.saas.enums.UserGrantErrorCode.USER_GRANT_MENU_NOT_BUTTON;
import static cn.iocoder.yudao.module.saas.enums.UserGrantErrorCode.USER_GRANT_MENU_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.UserGrantErrorCode.USER_GRANT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.UserGrantErrorCode.USER_GRANT_REASON_EMPTY;
import static cn.iocoder.yudao.module.saas.enums.UserGrantErrorCode.USER_GRANT_TYPE_INVALID;
import static cn.iocoder.yudao.module.saas.enums.UserGrantErrorCode.USER_GRANT_USER_ID_INVALID;

/**
 * 员工个体授权 Service 实现（写侧 + 列表）
 *
 * <h3>三个必须记住的约定</h3>
 * <ol>
 *   <li><b>只能授按钮（type=3）</b>：页面级（type=2）的拒绝会让前端路由整片消失，
 *       语义是「这个人不该有这个岗位」，那是角色该干的事。</li>
 *   <li><b>改了就要清缓存</b>：鉴权走 {@code UserGrantPermissionSpiImpl} 的 Redis 缓存，
 *       不清缓存的表现是「给了但没生效」，而人只会去查代码不会去查缓存。</li>
 *   <li><b>撤销是逻辑删除</b>：保留行才能回答「他上个月是不是有过财务权限」。
 *       唯一索引是 WHERE deleted = 0 的部分索引，撤了还能重新授。</li>
 * </ol>
 */
@Service
@Validated
@Slf4j
public class UserGrantServiceImpl implements UserGrantService {

    @Resource
    private UserGrantMapper userGrantMapper;

    /** 底座 system 模块的 MenuMapper，字段名带业务前缀避免跨模块同名注入撞车 */
    @Resource
    private MenuMapper userGrantMenuMapper;

    // ==================== 读 ====================

    @Override
    public List<UserGrantRespVO> getGrantList(Long userId) {
        validateUserId(userId);
        List<UserGrantDO> grants = userGrantMapper.selectListByUserId(userId);
        if (CollUtil.isEmpty(grants)) {
            return Collections.emptyList();
        }
        Map<Long, MenuDO> menuMap = loadMenuMap(grants.stream()
                .map(UserGrantDO::getMenuId).filter(Objects::nonNull).collect(Collectors.toSet()));

        LocalDateTime now = LocalDateTime.now();
        List<UserGrantRespVO> result = new ArrayList<>(grants.size());
        for (UserGrantDO grant : grants) {
            UserGrantRespVO vo = BeanUtils.toBean(grant, UserGrantRespVO.class);
            MenuDO menu = menuMap.get(grant.getMenuId());
            if (menu != null) {
                vo.setMenuName(menu.getName());
                vo.setPermission(menu.getPermission());
            }
            // 过期行不删：管理员要能看到「这条已经过期了」，否则会以为授权没生效
            vo.setExpired(grant.getExpireTime() != null && grant.getExpireTime().isBefore(now));
            result.add(vo);
        }
        return result;
    }

    // ==================== 写 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = UserGrantCacheKeys.USER_GRANT_PERMISSION, key = "#reqVO.userId")
    public void grant(UserGrantSaveReqVO reqVO) {
        validateUserId(reqVO.getUserId());
        validateGrantType(reqVO.getGrantType());
        validateExpireTime(reqVO.getExpireTime());
        if (CollUtil.isEmpty(reqVO.getMenuIds())) {
            throw exception(USER_GRANT_MENU_EMPTY);
        }
        if (reqVO.getReason() == null || reqVO.getReason().trim().isEmpty()) {
            throw exception(USER_GRANT_REASON_EMPTY);
        }
        String reason = reqVO.getReason().trim();

        // 去重：前端树里父子节点都勾上时会带重复 id，重复插入会撞唯一索引
        Set<Long> menuIds = new LinkedHashSet<>(reqVO.getMenuIds());
        menuIds.remove(null);
        if (menuIds.isEmpty()) {
            throw exception(USER_GRANT_MENU_EMPTY);
        }
        validateMenus(menuIds);

        for (Long menuId : menuIds) {
            // 不看是否过期：过期行仍占着唯一索引，必须改它而不是插新行
            UserGrantDO exist = userGrantMapper.selectByUserIdAndMenuId(reqVO.getUserId(), menuId);
            if (exist == null) {
                UserGrantDO createObj = new UserGrantDO();
                createObj.setUserId(reqVO.getUserId());
                createObj.setMenuId(menuId);
                createObj.setGrantType(reqVO.getGrantType());
                createObj.setExpireTime(reqVO.getExpireTime());
                createObj.setReason(reason);
                userGrantMapper.insert(createObj);
                continue;
            }
            UserGrantDO updateObj = new UserGrantDO();
            updateObj.setId(exist.getId());
            updateObj.setGrantType(reqVO.getGrantType());
            updateObj.setExpireTime(reqVO.getExpireTime());
            updateObj.setReason(reason);
            userGrantMapper.updateById(updateObj);
            // MyBatis-Plus 默认跳过 null 列，所以「把到期时间改成永久」必须显式置空，
            // 否则接口返回成功、库里还是老时间（DeptTreeServiceImpl 踩过同一个坑）
            if (reqVO.getExpireTime() == null) {
                userGrantMapper.update(null, new LambdaUpdateWrapper<UserGrantDO>()
                        .eq(UserGrantDO::getId, exist.getId())
                        .set(UserGrantDO::getExpireTime, null));
            }
        }
        log.info("[grant][操作人({}) 给员工({}) 配置个体授权 type={} menuIds={} 原因={}]",
                getLoginUserId(), reqVO.getUserId(), reqVO.getGrantType(), menuIds, reason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = UserGrantCacheKeys.USER_GRANT_PERMISSION, key = "#userId")
    public void revoke(Long userId, Long menuId) {
        validateUserId(userId);
        if (menuId == null) {
            throw exception(USER_GRANT_MENU_EMPTY);
        }
        UserGrantDO exist = userGrantMapper.selectByUserIdAndMenuId(userId, menuId);
        if (exist == null) {
            throw exception(USER_GRANT_NOT_EXISTS);
        }
        // 逻辑删除：行还在，只把 deleted 置 1，保留「谁在什么时候给过什么」的痕迹
        userGrantMapper.deleteById(exist.getId());
        log.info("[revoke][操作人({}) 撤销员工({}) 的个体授权 menuId={}]", getLoginUserId(), userId, menuId);
    }

    // ==================== 校验 ====================

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw exception(USER_GRANT_USER_ID_INVALID);
        }
    }

    private void validateGrantType(Integer grantType) {
        if (!UserGrantDO.GRANT_TYPE_EXTRA.equals(grantType) && !UserGrantDO.GRANT_TYPE_DENY.equals(grantType)) {
            throw exception(USER_GRANT_TYPE_INVALID);
        }
    }

    private void validateExpireTime(LocalDateTime expireTime) {
        if (expireTime != null && !expireTime.isAfter(LocalDateTime.now())) {
            throw exception(USER_GRANT_EXPIRE_INVALID);
        }
    }

    /**
     * 校验权限点：必须存在、启用、type=3
     *
     * 分三种错误报，而不是笼统的「参数不对」：
     * 选到了菜单（type=2）是最常见的误操作，提示要能让人立刻知道该改哪儿。
     */
    private void validateMenus(Set<Long> menuIds) {
        Map<Long, MenuDO> menuMap = loadMenuMap(menuIds);
        int notButton = 0;
        int notExists = 0;
        for (Long menuId : menuIds) {
            MenuDO menu = menuMap.get(menuId);
            if (menu == null || !CommonStatusEnum.ENABLE.getStatus().equals(menu.getStatus())) {
                notExists++;
                continue;
            }
            if (!MenuTypeEnum.BUTTON.getType().equals(menu.getType())) {
                notButton++;
            }
        }
        if (notExists > 0) {
            throw exception(USER_GRANT_MENU_NOT_EXISTS);
        }
        if (notButton > 0) {
            throw exception(USER_GRANT_MENU_NOT_BUTTON, notButton);
        }
    }

    private Map<Long, MenuDO> loadMenuMap(Set<Long> menuIds) {
        if (CollUtil.isEmpty(menuIds)) {
            return Collections.emptyMap();
        }
        List<MenuDO> menus = userGrantMenuMapper.selectList(MenuDO::getId, menuIds);
        if (CollUtil.isEmpty(menus)) {
            return Collections.emptyMap();
        }
        // 用 Map 而不是 list.stream().collect(toMap)：菜单被删后可能查不到，不能因此 NPE
        return menus.stream().collect(Collectors.toMap(MenuDO::getId, Function.identity(),
                (a, b) -> a, LinkedHashMap::new));
    }

}
