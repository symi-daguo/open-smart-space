/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.aftersale;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleSolutionDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface AftersaleSolutionMapper extends BaseMapperX<AftersaleSolutionDO> {

    default List<AftersaleSolutionDO> selectListOrdered() {
        return selectList(new LambdaQueryWrapperX<AftersaleSolutionDO>()
                .orderByAsc(AftersaleSolutionDO::getSort)
                .orderByAsc(AftersaleSolutionDO::getId));
    }

    default AftersaleSolutionDO selectByName(String name) {
        List<AftersaleSolutionDO> list = selectList(new LambdaQueryWrapperX<AftersaleSolutionDO>()
                .eq(AftersaleSolutionDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

}
