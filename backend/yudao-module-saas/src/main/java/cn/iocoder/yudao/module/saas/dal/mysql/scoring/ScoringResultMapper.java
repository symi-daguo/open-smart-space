/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.scoring;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoringResultDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;


@Mapper
public interface ScoringResultMapper extends BaseMapperX<ScoringResultDO> {

    default List<ScoringResultDO> selectListByEvent(Long eventId) {
        return selectList(new LambdaQueryWrapperX<ScoringResultDO>()
                .eq(ScoringResultDO::getEventId, eventId)
                .orderByAsc(ScoringResultDO::getRankNo));
    }
}
