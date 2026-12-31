/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceObjectBindingDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 空间对象绑定 Mapper
 */
@Mapper
public interface SpaceObjectBindingMapper extends BaseMapperX<SpaceObjectBindingDO> {

    default SpaceObjectBindingDO selectByPackageAndObject(Long packageId, String objectId) {
        return selectOne(new LambdaQueryWrapperX<SpaceObjectBindingDO>()
                .eq(SpaceObjectBindingDO::getPackageId, packageId)
                .eq(SpaceObjectBindingDO::getObjectId, objectId));
    }

    default List<SpaceObjectBindingDO> selectListByPackageId(Long packageId) {
        return selectList(new LambdaQueryWrapperX<SpaceObjectBindingDO>()
                .eq(SpaceObjectBindingDO::getPackageId, packageId));
    }

    default Long countByPackageId(Long packageId) {
        return selectCount(SpaceObjectBindingDO::getPackageId, packageId);
    }
}
