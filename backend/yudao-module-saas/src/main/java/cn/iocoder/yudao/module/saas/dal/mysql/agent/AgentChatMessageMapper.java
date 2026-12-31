/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.agent;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentChatMessageDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 对话消息 Mapper
 */
@Mapper
public interface AgentChatMessageMapper extends BaseMapperX<AgentChatMessageDO> {

    /** 打开会话：按时间正序取全量，前端直接渲染成气泡 */
    default List<AgentChatMessageDO> selectBySession(Long tenantId, Long sessionId) {
        return selectList(new LambdaQueryWrapperX<AgentChatMessageDO>()
                .eq(AgentChatMessageDO::getTenantId, tenantId)
                .eq(AgentChatMessageDO::getSessionId, sessionId)
                .orderByAsc(AgentChatMessageDO::getCreateTime)
                .orderByAsc(AgentChatMessageDO::getId));
    }

    /**
     * 会话列表的 preview：该会话最后一条助手回答的前 60 字
     *
     * 单独一条 LIMIT 1 而不是把整段历史拉回来再取最后一条：
     * 一个会话可能有上百条消息、每段回答几千字，列表页 10 条会话就是十倍浪费。
     * 索引 (tenant_id, session_id, create_time) 正好覆盖这个查询。
     */
    @Select("""
            SELECT content
              FROM crm_agent_chat_message
             WHERE tenant_id = #{tenantId} AND session_id = #{sessionId}
               AND role = 2 AND deleted = 0
             ORDER BY create_time DESC, id DESC
             LIMIT 1
            """)
    String selectLastAssistantContent(@Param("tenantId") Long tenantId, @Param("sessionId") Long sessionId);

    /**
     * 取某个会话最近 N 条「用户提问」（role = 1），按 create_time 倒序，调用方自行反转成由旧到新。
     *
     * <p>用途：续会话的指代性追问（「那超过十米怎么处理？」）单独拿去 embedding 会召回 0，
     * 需要把前几轮提问拼进检索串 —— 拼好的串只用于检索，不落库。
     *
     * <p>只取 user：assistant 的回答可能已偏离原意，拼进去反而干扰召回。
     *
     * <p>带 user_id：sessionId 是前端传上来的，不加用户过滤就等于允许把同事的提问读进检索上下文。
     *
     * <p>只 select 非 jsonb 列：tool_steps / refs 需要 JsonbTypeHandler 才能读回 String，
     * 这里用不到，避开省得依赖 resultMap 的类型处理器。
     */
    @Select("""
            SELECT id, tenant_id, session_id, user_id, source, role, content, cost_ms, deleted, create_time
              FROM crm_agent_chat_message
             WHERE tenant_id = #{tenantId} AND session_id = #{sessionId} AND user_id = #{userId}
               AND role = 1 AND deleted = 0
             ORDER BY create_time DESC, id DESC
             LIMIT #{limit}
            """)
    List<AgentChatMessageDO> selectRecentUserMessages(@Param("tenantId") Long tenantId,
                                                      @Param("sessionId") Long sessionId,
                                                      @Param("userId") Long userId,
                                                      @Param("limit") int limit);

    /**
     * 聊天日历：某个月每天问了多少句
     *
     * 手写 deleted = 0 —— @TableLogic 对原生 SQL 不生效；漏写会把删掉的会话也算进日历。
     * 只统计 role = 1（用户提问）：把回答行也算进去的话日历数量会是提问数的两倍，没有意义。
     *
     * source 传 0（或 null）表示两个来源合并统计。用「0 = 全部」这种哨兵值而不是 "source = #{source}"：
     * 后者传 null 时恒不成立，而且 null 参数会让 PG 报「could not determine data type of parameter」。
     *
     * @param source 1=经营助手 2=知识问答 0=全部
     * @return 每行 date（YYYY-MM-DD） + cnt
     */
    @Select("""
            SELECT to_char(create_time, 'YYYY-MM-DD') AS "date", count(*) AS cnt
              FROM crm_agent_chat_message
             WHERE tenant_id = #{tenantId} AND user_id = #{userId}
               AND (#{source} = 0 OR source = #{source})
               AND deleted = 0
               AND role = 1
               AND create_time >= #{start} AND create_time < #{end}
             GROUP BY 1
             ORDER BY 1
            """)
    List<Map<String, Object>> countByDay(@Param("tenantId") Long tenantId, @Param("userId") Long userId,
                                        @Param("source") Integer source,
                                        @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

}
