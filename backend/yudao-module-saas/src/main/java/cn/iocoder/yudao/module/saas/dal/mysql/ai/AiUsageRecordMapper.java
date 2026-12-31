/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.ai;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.ai.AiUsageRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * AI 调用用量账本 Mapper。
 */
@Mapper
public interface AiUsageRecordMapper extends BaseMapperX<AiUsageRecordDO> {

    /**
     * 按 requestId 取已有记录（同租户）。唯一索引保证同 requestId 不重复记账；
     * 查重先于插入，并发撞唯一键时由调用方再查一次兜底。
     */
    default AiUsageRecordDO selectByRequestId(Long tenantId, String requestId) {
        return selectOne(new LambdaQueryWrapperX<AiUsageRecordDO>()
                .eq(AiUsageRecordDO::getTenantId, tenantId)
                .eq(AiUsageRecordDO::getRequestId, requestId)
                .last("LIMIT 1"));
    }

    default PageResult<AiUsageRecordDO> selectPage(PageParam pageParam, String scene) {
        LambdaQueryWrapperX<AiUsageRecordDO> wrapper = new LambdaQueryWrapperX<AiUsageRecordDO>()
                .eqIfPresent(AiUsageRecordDO::getScene, scene)
                .orderByDesc(AiUsageRecordDO::getId);
        return selectPage(pageParam, wrapper);
    }

    /** 汇总区间内的记录（按创建时间 >= 截止时间），场景可空 */
    default List<AiUsageRecordDO> selectListSince(LocalDateTime cutoff, String scene) {
        LambdaQueryWrapperX<AiUsageRecordDO> wrapper = new LambdaQueryWrapperX<AiUsageRecordDO>()
                .geIfPresent(AiUsageRecordDO::getCreateTime, cutoff)
                .eqIfPresent(AiUsageRecordDO::getScene, scene);
        return selectList(wrapper);
    }
}
