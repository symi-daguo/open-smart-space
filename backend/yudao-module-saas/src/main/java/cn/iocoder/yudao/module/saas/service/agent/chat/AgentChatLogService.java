/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.chat;

import java.util.List;

/**
 * 对话日志写入（只负责落库，不做业务判断）
 *
 * 定位：**旁路能力**。chat / kb ask 的成功路径上调它，失败只 warn ——
 * 日志写不进去不能让用户问不了问题。
 *
 * 事务边界：每条消息的「插入消息 + 刷新会话 last_time/msg_count」在同一个事务里，
 * 避免出现「消息进去了但会话列表里最后活跃时间没变」这种看起来像丢消息的状态。
 */
public interface AgentChatLogService {

    /** 来源：经营助手 */
    int SOURCE_AGENT = 1;
    /** 来源：知识问答 */
    int SOURCE_KB = 2;

    /** 角色：用户 */
    int ROLE_USER = 1;
    /** 角色：助手 */
    int ROLE_ASSISTANT = 2;

    /**
     * 追加一条用户提问
     *
     * @param sessionId 为空则新建会话（title 取 content 前 40 字）；传入时会校验归属，
     *                  不属于该用户时**另开一个会话**而不是报错（日志不能影响回答）
     * @return 实际写入的会话编号（新建时为新 id）
     */
    Long appendUserMessage(Long sessionId, Integer source, String content, Long userId);

    /**
     * 追加一条助手回答
     *
     * @param toolSteps agent 的工具调用链（[{tool,label,ok,note}]），kb 传 null
     * @param refs      kb 的引用（[{title,content,score,headingPath}]），agent 传 null
     */
    void appendAssistantMessage(Long sessionId, Integer source, String content,
                                List<?> toolSteps, List<?> refs, Integer costMs, Long userId);

    /**
     * 把会话绑定到客户/项目（用于历史会话按客户或项目追溯）；只更新属于该用户的会话
     */
    void bindSession(Long sessionId, Long customerId, Long projectId, Long deptId, Long userId);

}
