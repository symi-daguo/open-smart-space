/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.commission;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface CommissionItemMapper extends BaseMapperX<CommissionItemDO> {
    default List<CommissionItemDO> selectBySettlementId(Long settlementId) {
        return selectList(new LambdaQueryWrapperX<CommissionItemDO>()
                .eq(CommissionItemDO::getSettlementId, settlementId)
                .orderByDesc(CommissionItemDO::getBizTime));
    }

    default List<CommissionItemDO> selectByBiz(Integer bizType, Long bizId) {
        return selectList(new LambdaQueryWrapperX<CommissionItemDO>()
                .eq(CommissionItemDO::getBizType, bizType)
                .eq(CommissionItemDO::getBizId, bizId));
    }
}
