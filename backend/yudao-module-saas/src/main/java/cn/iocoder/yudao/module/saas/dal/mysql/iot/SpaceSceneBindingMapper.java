/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceSceneBindingDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 空间场景绑定 Mapper
 */
@Mapper
public interface SpaceSceneBindingMapper extends BaseMapperX<SpaceSceneBindingDO> {

    default SpaceSceneBindingDO selectByPackageAndSceneKey(Long packageId, String sceneKey) {
        return selectOne(new LambdaQueryWrapperX<SpaceSceneBindingDO>()
                .eq(SpaceSceneBindingDO::getPackageId, packageId)
                .eq(SpaceSceneBindingDO::getSceneKey, sceneKey));
    }

    default List<SpaceSceneBindingDO> selectListByPackageId(Long packageId) {
        return selectList(new LambdaQueryWrapperX<SpaceSceneBindingDO>()
                .eq(SpaceSceneBindingDO::getPackageId, packageId));
    }

    default Long countByPackageId(Long packageId) {
        return selectCount(SpaceSceneBindingDO::getPackageId, packageId);
    }
}
