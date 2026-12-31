/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.chat;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatCalendarItemVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatMessageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatSessionRespVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 对话日志查询（历史列表 / 打开会话 / 日历 / 删除）
 *
 * 所有方法都只返回「当前登录用户」自己的数据：
 * userId 一律从登录态取，接口不接受前端传 userId —— 传了就能看别人的对话。
 */
public interface AgentChatSessionService {

    /** 我的会话分页；date 只取最后活跃在这天的会话，可为 null */
    PageResult<AgentChatSessionRespVO> page(Integer source, LocalDate date, PageParam pageParam);

    /** 我的会话分页（可按归档客户/项目筛选） */
    default PageResult<AgentChatSessionRespVO> page(Integer source, LocalDate date, Long customerId,
                                                    Long projectId, PageParam pageParam) {
        return page(source, date, pageParam);
    }

    /** 打开会话：非本人会话抛 {@code AGENT_CHAT_SESSION_NOT_EXISTS} */
    List<AgentChatMessageRespVO> listMessages(Long sessionId);

    /** 聊天日历；month 形如 yyyy-MM，空则取当月 */
    List<AgentChatCalendarItemVO> calendar(String month);

    /** 删除会话（逻辑删除，连带该会话的消息） */
    void deleteSession(Long sessionId);

}
