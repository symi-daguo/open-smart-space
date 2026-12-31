/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 空间树 Mapper
 *
 * 只有单表查询：实例 / 设备的统计走 SpaceInstanceMapper 的原生 SQL，
 * 不在这里 JOIN —— 一 JOIN 就要处理 PG 的 tenant 拦截器给两张表都补条件的问题，
 * 单表查询最不容易出岔子。
 */
@Mapper
public interface SpaceMapper extends BaseMapperX<SpaceDO> {

    /** 一个项目下的全部空间，按「层级 → 排序 → id」排好，Service 直接拿去建树 */
    default List<SpaceDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<SpaceDO>()
                .eq(SpaceDO::getProjectId, projectId)
                .orderByAsc(SpaceDO::getLevel)
                .orderByAsc(SpaceDO::getSort)
                .orderByAsc(SpaceDO::getId));
    }

    /**
     * 同级重名校验
     *
     * 必须带上 parentId：不同父级下可以同名（「1 楼」和「2 楼」各有一个「洗手间」）。
     * selectList + LIMIT 1，不用 selectOne —— MP 3.5.17 + PG 下 selectOne 会踩 statement closed。
     *
     * excludeId 用于修改场景（重名的是自己不算冲突）。
     */
    default SpaceDO selectBySiblingName(Long projectId, Long parentId, String name, Long excludeId) {
        LambdaQueryWrapperX<SpaceDO> wrapper = new LambdaQueryWrapperX<SpaceDO>()
                .eq(SpaceDO::getProjectId, projectId)
                .eq(SpaceDO::getParentId, parentId)
                .eq(SpaceDO::getName, name);
        if (excludeId != null) {
            wrapper.ne(SpaceDO::getId, excludeId);
        }
        wrapper.last("LIMIT 1");
        List<SpaceDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 直接子空间（删除守卫用） */
    default Long selectCountByParentId(Long parentId) {
        return selectCount(new LambdaQueryWrapperX<SpaceDO>()
                .eq(SpaceDO::getParentId, parentId));
    }

    /**
     * 子树：path 前缀匹配（不含自己）
     *
     * prefix 是「带结尾斜杠」的前缀，如 /100/205/，
     * 所以 /100/2050/ 这种「前缀相同但 id 不同」的兄弟不会被误伤 ——
     * 没写结尾斜杠的话 'LIKE /100/205%' 会把 2050 也捞进来。
     */
    default List<SpaceDO> selectListByPathPrefix(String prefix) {
        return selectList(new LambdaQueryWrapperX<SpaceDO>()
                .likeRight(SpaceDO::getPath, prefix)
                .orderByAsc(SpaceDO::getLevel));
    }

}
