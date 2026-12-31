/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.agent;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentPolicyDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface AgentPolicyMapper extends BaseMapperX<AgentPolicyDO> {

    /** 一个机器人账号只有一份策略（uk_agent_policy），没有就是没配过 */
    default AgentPolicyDO selectByRobotUserId(Long robotUserId) {
        List<AgentPolicyDO> list = selectList(new LambdaQueryWrapperX<AgentPolicyDO>()
                .eq(AgentPolicyDO::getRobotUserId, robotUserId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

}
