/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.mkt;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GamePrizeDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface GamePrizeMapper extends BaseMapperX<GamePrizeDO> {

    default List<GamePrizeDO> selectListByActivity(Long activityId) {
        return selectList(new LambdaQueryWrapperX<GamePrizeDO>()
                .eq(GamePrizeDO::getActivityId, activityId)
                .orderByAsc(GamePrizeDO::getSort));
    }
}
