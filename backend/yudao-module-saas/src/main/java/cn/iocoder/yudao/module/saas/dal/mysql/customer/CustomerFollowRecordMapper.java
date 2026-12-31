/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.customer;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFollowRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 客户跟进记录 Mapper
 *
 * tenant_id 由租户拦截器自动追加，deleted = 0 由 @TableLogic 自动追加，这里不手写。
 */
@Mapper
public interface CustomerFollowRecordMapper extends BaseMapperX<CustomerFollowRecordDO> {

    /** 按客户编号取跟进记录：最新在前（create_time 倒序，同毫秒再按 id 倒序兜底） */
    default List<CustomerFollowRecordDO> selectListByCustomerId(Long customerId) {
        return selectList(new LambdaQueryWrapperX<CustomerFollowRecordDO>()
                .eq(CustomerFollowRecordDO::getCustomerId, customerId)
                .orderByDesc(CustomerFollowRecordDO::getCreateTime)
                .orderByDesc(CustomerFollowRecordDO::getId));
    }
}
