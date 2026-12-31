/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.scoring;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.scoring.ScoreRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;


@Mapper
public interface ScoreRecordMapper extends BaseMapperX<ScoreRecordDO> {

    /** 某场的全部打分记录（含作废，调用方自己按 invalid 过滤） */
    default List<ScoreRecordDO> selectListBySession(Long sessionId) {
        return selectList(new LambdaQueryWrapperX<ScoreRecordDO>()
                .eq(ScoreRecordDO::getSessionId, sessionId)
                .orderByAsc(ScoreRecordDO::getCreateTime));
    }

    /** 某人在这场是否已投过票 —— 提交前的前置判断，库上还有唯一索引兜底 */
    default ScoreRecordDO selectBySessionAndOpenid(Long sessionId, String openid) {
        List<ScoreRecordDO> list = selectList(new LambdaQueryWrapperX<ScoreRecordDO>()
                .eq(ScoreRecordDO::getSessionId, sessionId)
                .eq(ScoreRecordDO::getOpenid, openid)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
