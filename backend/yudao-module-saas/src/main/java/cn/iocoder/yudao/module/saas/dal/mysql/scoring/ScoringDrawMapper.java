/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.scoring;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoringDrawDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;


@Mapper
public interface ScoringDrawMapper extends BaseMapperX<ScoringDrawDO> {

    default List<ScoringDrawDO> selectListBySession(Long sessionId) {
        return selectList(new LambdaQueryWrapperX<ScoringDrawDO>()
                .eq(ScoringDrawDO::getSessionId, sessionId)
                .orderByDesc(ScoringDrawDO::getId));
    }
}
