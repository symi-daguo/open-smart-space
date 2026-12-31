/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceObjectTransformDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 空间对象变换覆盖 Mapper
 */
@Mapper
public interface SpaceObjectTransformMapper extends BaseMapperX<SpaceObjectTransformDO> {

    default SpaceObjectTransformDO selectByPackageAndObject(Long packageId, String objectId) {
        return selectOne(new LambdaQueryWrapperX<SpaceObjectTransformDO>()
                .eq(SpaceObjectTransformDO::getPackageId, packageId)
                .eq(SpaceObjectTransformDO::getObjectId, objectId));
    }

    default List<SpaceObjectTransformDO> selectListByPackageId(Long packageId) {
        return selectList(new LambdaQueryWrapperX<SpaceObjectTransformDO>()
                .eq(SpaceObjectTransformDO::getPackageId, packageId));
    }

    default Long countByPackageId(Long packageId) {
        return selectCount(SpaceObjectTransformDO::getPackageId, packageId);
    }
}
