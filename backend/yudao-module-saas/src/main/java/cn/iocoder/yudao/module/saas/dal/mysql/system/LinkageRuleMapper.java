/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.system;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.system.LinkageRuleDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 板块联动规则 Mapper
 *
 * <p>租户条件由 MyBatis-Plus 租户拦截器按 DO 自动补，不手写 tenant_id。
 */
@Mapper
public interface LinkageRuleMapper extends BaseMapperX<LinkageRuleDO> {

    default LinkageRuleDO selectByRuleCode(String ruleCode) {
        return selectOne(new LambdaQueryWrapperX<LinkageRuleDO>()
                .eq(LinkageRuleDO::getRuleCode, ruleCode)
                .last("LIMIT 1"));
    }
}