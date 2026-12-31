/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.commission;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionRuleDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface CommissionRuleMapper extends BaseMapperX<CommissionRuleDO> {
    default List<CommissionRuleDO> selectScopedList(Long deptId) {
        LambdaQueryWrapperX<CommissionRuleDO> wrapper = new LambdaQueryWrapperX<>();
        DeptScopeUtils.applyDeptScope(wrapper, CommissionRuleDO::getDeptId, deptId);
        wrapper.orderByDesc(CommissionRuleDO::getId);
        return selectList(wrapper);
    }

    default CommissionRuleDO selectEnabled(Long ruleId) {
        if (ruleId != null) {
            return selectById(ruleId);
        }
        List<CommissionRuleDO> list = selectList(new LambdaQueryWrapperX<CommissionRuleDO>()
                .eq(CommissionRuleDO::getBizType, 1)
                .eq(CommissionRuleDO::getStatus, 1)
                .orderByAsc(CommissionRuleDO::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
