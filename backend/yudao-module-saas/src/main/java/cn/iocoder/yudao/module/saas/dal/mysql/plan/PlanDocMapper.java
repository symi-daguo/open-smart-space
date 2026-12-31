/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDocDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface PlanDocMapper extends BaseMapperX<PlanDocDO> {

    /**
     * 按方案查册子
     *
     * <p>用 selectList + LIMIT 1 而不是 selectOne：MyBatis-Plus 在 PG 下
     * selectOne 之后会关掉 statement，个别场景报错（全项目统一避开）。
     */
    default PlanDocDO selectByPlanId(Long planId) {
        List<PlanDocDO> list = selectList(new LambdaQueryWrapperX<PlanDocDO>()
                .eq(PlanDocDO::getPlanId, planId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    default void deleteByPlanId(Long planId) {
        delete(new LambdaQueryWrapperX<PlanDocDO>()
                .eq(PlanDocDO::getPlanId, planId));
    }
}
