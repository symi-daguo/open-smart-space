/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.system;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.system.UserGrantDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 员工个体授权 Mapper
 *
 * 租户条件由 TenantLineInnerInterceptor 自动追加，逻辑删除由 {@code @TableLogic} 自动追加，
 * 这里不手写 tenant_id / deleted（有 DO 的表都不手写）。
 *
 * 所有「可能拿多行」的查询都走 selectList + LIMIT 1，不用 selectOne：
 * MP + PG 下 selectOne 拿到多行会抛 "statement closed"（本仓库已踩过）。
 */
@Mapper
public interface UserGrantMapper extends BaseMapperX<UserGrantDO> {

    /**
     * 某员工的全部个体授权（含已过期）
     *
     * 管理页要能看到「这条已经过期了」，过期行不能像逻辑删除那样直接消失，
     * 否则管理员会以为授权没生效。
     */
    default List<UserGrantDO> selectListByUserId(Long userId) {
        return selectList(new LambdaQueryWrapperX<UserGrantDO>()
                .eq(UserGrantDO::getUserId, userId)
                .orderByDesc(UserGrantDO::getId));
    }

    /**
     * 某员工**未过期**的个体授权，权限计算的唯一入口
     *
     * 过期判断放 SQL 不放内存：授权行数随员工数增长，
     * 拉全量再过滤会让每次权限判断都带上一次多余扫描。
     */
    default List<UserGrantDO> selectValidListByUserId(Long userId) {
        return selectList(new LambdaQueryWrapperX<UserGrantDO>()
                .eq(UserGrantDO::getUserId, userId)
                .and(w -> w.isNull(UserGrantDO::getExpireTime)
                        .or().gt(UserGrantDO::getExpireTime, LocalDateTime.now()))
                .orderByDesc(UserGrantDO::getId));
    }

    /**
     * 某员工对某权限的唯一有效授权（唯一索引保证最多一条，仍用 LIMIT 1 兜底）
     *
     * 注意：不看是否过期 —— 过期行也占着唯一索引，重新授予时必须改这条而不是插新行。
     */
    default UserGrantDO selectByUserIdAndMenuId(Long userId, Long menuId) {
        List<UserGrantDO> list = selectList(new LambdaQueryWrapperX<UserGrantDO>()
                .eq(UserGrantDO::getUserId, userId)
                .eq(UserGrantDO::getMenuId, menuId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 该员工的授权条数（含过期），列表页上显示「已配置 N 条」用 */
    default long selectCountByUserId(Long userId) {
        Long count = selectCount(UserGrantDO::getUserId, userId);
        return count == null ? 0L : count;
    }

}
