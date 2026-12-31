/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.mkt;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.mkt.GameUserDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface GameUserMapper extends BaseMapperX<GameUserDO> {

    /** 一人一活动一行；用 selectList + LIMIT 1（项目统一约定，不用 selectOne） */
    default GameUserDO selectByActivityAndOpenid(Long activityId, String openid) {
        List<GameUserDO> list = selectList(new LambdaQueryWrapperX<GameUserDO>()
                .eq(GameUserDO::getActivityId, activityId)
                .eq(GameUserDO::getOpenid, openid)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
