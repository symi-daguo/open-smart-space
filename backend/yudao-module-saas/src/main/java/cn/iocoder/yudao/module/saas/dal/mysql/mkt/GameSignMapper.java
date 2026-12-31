/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.mkt;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameSignDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface GameSignMapper extends BaseMapperX<GameSignDO> {

    default GameSignDO selectByDate(Long activityId, String openid, java.time.LocalDate date) {
        List<GameSignDO> list = selectList(new LambdaQueryWrapperX<GameSignDO>()
                .eq(GameSignDO::getActivityId, activityId)
                .eq(GameSignDO::getOpenid, openid)
                .eq(GameSignDO::getSignDate, date)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
