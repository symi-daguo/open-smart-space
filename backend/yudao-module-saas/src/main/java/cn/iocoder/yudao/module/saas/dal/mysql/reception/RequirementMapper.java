/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.reception;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.RequirementDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RequirementMapper extends BaseMapperX<RequirementDO> {

    default RequirementDO selectByReceptionId(Long receptionId) {
        return selectOne(new LambdaQueryWrapperX<RequirementDO>()
                .eq(RequirementDO::getReceptionId, receptionId)
                .last("LIMIT 1"));
    }

    /**
     * 生成方案草稿时按需求单加行锁，串行化同一需求的并发生成请求。
     * 必须在外层事务内调用；租户与逻辑删除条件由 MyBatis-Plus 拦截器自动追加。
     */
    default RequirementDO selectByIdForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<RequirementDO>()
                .eq(RequirementDO::getId, id)
                .last("FOR UPDATE"));
    }
}