/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stats;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.stats.WorkbenchWidgetDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface WorkbenchWidgetMapper extends BaseMapperX<WorkbenchWidgetDO> {

    default List<WorkbenchWidgetDO> selectListAll() {
        return selectList(new LambdaQueryWrapperX<WorkbenchWidgetDO>()
                .orderByAsc(WorkbenchWidgetDO::getSort)
                .orderByAsc(WorkbenchWidgetDO::getId));
    }

}
