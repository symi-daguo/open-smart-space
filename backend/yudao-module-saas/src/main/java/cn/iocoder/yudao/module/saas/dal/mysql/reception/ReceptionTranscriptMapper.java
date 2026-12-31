/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.reception;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionTranscriptDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ReceptionTranscriptMapper extends BaseMapperX<ReceptionTranscriptDO> {

    default List<ReceptionTranscriptDO> selectListByReceptionId(Long receptionId) {
        return selectList(new LambdaQueryWrapperX<ReceptionTranscriptDO>()
                .eq(ReceptionTranscriptDO::getReceptionId, receptionId)
                .orderByDesc(ReceptionTranscriptDO::getId));
    }
}