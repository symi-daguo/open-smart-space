/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.screen;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.screen.ScreenWidgetConfigDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ScreenWidgetConfigMapper extends BaseMapperX<ScreenWidgetConfigDO> {

    /** 全部配置（后台管理页用） */
    default List<ScreenWidgetConfigDO> selectAllSorted() {
        return selectList(new LambdaQueryWrapperX<ScreenWidgetConfigDO>()
                .orderByAsc(ScreenWidgetConfigDO::getSort)
                .orderByAsc(ScreenWidgetConfigDO::getId));
    }

    /** 只取启用的（大屏渲染用） */
    default List<ScreenWidgetConfigDO> selectEnabledSorted() {
        return selectList(new LambdaQueryWrapperX<ScreenWidgetConfigDO>()
                .eq(ScreenWidgetConfigDO::getEnabled, Boolean.TRUE)
                .orderByAsc(ScreenWidgetConfigDO::getSort)
                .orderByAsc(ScreenWidgetConfigDO::getId));
    }

    default ScreenWidgetConfigDO selectByKey(String widgetKey) {
        return selectOne(new LambdaQueryWrapperX<ScreenWidgetConfigDO>()
                .eq(ScreenWidgetConfigDO::getWidgetKey, widgetKey)
                .last("LIMIT 1"));
    }
}
