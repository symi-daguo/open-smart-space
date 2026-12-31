/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.agent;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentChatSessionDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * 对话会话 Mapper
 *
 * tenant_id / user_id 都显式写进条件，不依赖租户拦截器：
 * 跨租户读到别人的对话属于严重事故，多一层过滤不值钱。
 */
@Mapper
public interface AgentChatSessionMapper extends BaseMapperX<AgentChatSessionDO> {

    /**
     * 我的会话分页
     *
     * @param date 只取「最后活跃在这天」的会话，null 表示不筛
     */
    default PageResult<AgentChatSessionDO> selectPageByUser(PageParam pageParam, Long tenantId,
                                                            Long userId, Integer source, LocalDate date,
                                                            Long customerId, Long projectId) {
        LambdaQueryWrapperX<AgentChatSessionDO> query = new LambdaQueryWrapperX<AgentChatSessionDO>()
                .eq(AgentChatSessionDO::getTenantId, tenantId)
                .eq(AgentChatSessionDO::getUserId, userId)
                .eqIfPresent(AgentChatSessionDO::getSource, source)
                .eqIfPresent(AgentChatSessionDO::getCustomerId, customerId)
                .eqIfPresent(AgentChatSessionDO::getProjectId, projectId);
        if (date != null) {
            // 左闭右开：不能用 to_char(last_time) = 'yyyy-MM-dd'，那样索引失效
            query.ge(AgentChatSessionDO::getLastTime, date.atStartOfDay())
                    .lt(AgentChatSessionDO::getLastTime, date.plusDays(1).atStartOfDay());
        }
        query.orderByDesc(AgentChatSessionDO::getLastTime).orderByDesc(AgentChatSessionDO::getId);
        return selectPage(pageParam, query);
    }

    /** 兼容旧调用：不按客户/项目筛选 */
    default PageResult<AgentChatSessionDO> selectPageByUser(PageParam pageParam, Long tenantId,
                                                            Long userId, Integer source, LocalDate date) {
        return selectPageByUser(pageParam, tenantId, userId, source, date, null, null);
    }

    /** 首页悬浮窗：最近 N 条会话 */
    default List<AgentChatSessionDO> selectRecent(Long tenantId, Long userId, Integer source, Integer limit) {
        return selectList(new LambdaQueryWrapperX<AgentChatSessionDO>()
                .eq(AgentChatSessionDO::getTenantId, tenantId)
                .eq(AgentChatSessionDO::getUserId, userId)
                .eqIfPresent(AgentChatSessionDO::getSource, source)
                .orderByDesc(AgentChatSessionDO::getLastTime)
                .orderByDesc(AgentChatSessionDO::getId)
                .last("LIMIT " + (limit == null || limit <= 0 ? 5 : Math.min(limit, 50))));
    }

}
