/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.ai;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.ai.AiCapabilityConfigDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI 能力配置 Mapper。
 */
@Mapper
public interface AiCapabilityConfigMapper extends BaseMapperX<AiCapabilityConfigDO> {

    /** 取当前租户某条能力的配置（唯一索引保证至多一条） */
    default AiCapabilityConfigDO selectByCapability(String capability) {
        return selectOne(new LambdaQueryWrapperX<AiCapabilityConfigDO>()
                .eq(AiCapabilityConfigDO::getCapability, capability)
                .last("LIMIT 1"));
    }

    default List<AiCapabilityConfigDO> selectList() {
        return selectList(new LambdaQueryWrapperX<AiCapabilityConfigDO>()
                .orderByAsc(AiCapabilityConfigDO::getCapability));
    }
}
