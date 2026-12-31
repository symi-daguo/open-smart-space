/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpacePackageDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 3D 空间包 Mapper
 */
@Mapper
public interface SpacePackageMapper extends BaseMapperX<SpacePackageDO> {

    default PageResult<SpacePackageDO> selectPage(PageParam pageParam, String keyword, Long projectId) {
        LambdaQueryWrapperX<SpacePackageDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eqIfPresent(SpacePackageDO::getProjectId, projectId);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(SpacePackageDO::getTitle, keyword)
                    .or().like(SpacePackageDO::getPackageId, keyword));
        }
        wrapper.orderByDesc(SpacePackageDO::getId);
        return selectPage(pageParam, wrapper);
    }

    /** 同租户同 packageKey + version 唯一（不含 deleted：删除后可重导） */
    default SpacePackageDO selectByPackageIdAndVersion(String packageId, String version) {
        return selectOne(new LambdaQueryWrapperX<SpacePackageDO>()
                .eq(SpacePackageDO::getPackageId, packageId)
                .eq(SpacePackageDO::getVersion, version));
    }
}
