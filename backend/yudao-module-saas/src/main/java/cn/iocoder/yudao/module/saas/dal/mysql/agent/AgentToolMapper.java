/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.agent;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentToolDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface AgentToolMapper extends BaseMapperX<AgentToolDO> {

    default List<AgentToolDO> selectListByRobotUserId(Long robotUserId) {
        return selectList(new LambdaQueryWrapperX<AgentToolDO>()
                .eq(AgentToolDO::getRobotUserId, robotUserId)
                .orderByAsc(AgentToolDO::getToolName));
    }

    /**
     * 整体覆盖保存的「先删」一步。
     *
     * 走逻辑删除：agent_tool 上有 (robot_user_id, tool_name) WHERE deleted = 0 的部分唯一索引，
     * 逻辑删除后旧行不参与索引，紧接着插入同名工具不会撞键。
     */
    default void deleteByRobotUserId(Long robotUserId) {
        delete(new LambdaQueryWrapperX<AgentToolDO>()
                .eq(AgentToolDO::getRobotUserId, robotUserId));
    }

}
