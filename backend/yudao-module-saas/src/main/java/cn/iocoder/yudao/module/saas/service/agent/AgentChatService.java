/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import java.util.List;
import java.util.Map;

/**
 * 站内 AI 助手对话
 *
 * 定位：**给看板做「问答式解读」，不做写操作**。
 *   用户可以问「今天最该先做什么」「这个月毛利为什么低」「哪些项目拖期了」，
 *   助手基于当前的经营上下文回答，帮人省掉翻页找数的时间。
 *
 * 为什么不做 function calling 让它自己查库：
 *   ① 拿 LLM 的写权限风险太大（改数据、下单、发凭证都不可逆）；
 *   ② 看板场景的数据量很小，一次把上下文整包注入就够，没必要多轮工具往返。
 *   等真需要「帮我建个采购单」这类操作时，再走已有的 AgentToolHandler（那边有鉴权与审计）。
 */
public interface AgentChatService {

    /**
     * 当前是否可用（配了 key 且启用）
     *
     * @return available / reason / model（不含密钥）
     */
    Map<String, Object> getStatus();

    /**
     * 对话
     *
     * @param message   用户问题
     * @param history   历史消息（role/content 交替，最多保留最近若干条）
     * @param sessionId 对话日志的会话编号；为空表示新会话（后端创建后随结果回传）
     * @return answer / model / contextChars（本次注入上下文多大）/ sessionId
     */
    Map<String, Object> chat(String message, List<Map<String, Object>> history, Long sessionId);

    /**
     * 对话（可绑定客户/项目归档）
     *
     * @param customerId 归档客户编号；非空时注入客户 360 上下文，回答成功后写入 crm_qa_archive(source=chat)
     * @param projectId  归档项目编号；customerId 为空时由项目反推客户
     */
    default Map<String, Object> chat(String message, List<Map<String, Object>> history, Long sessionId,
                                     Long customerId, Long projectId) {
        return chat(message, history, sessionId);
    }

    /**
     * 执行一条「已由用户确认」的写操作
     *
     * 为什么单独一个入口而不是让 chat 带个 confirmed=true：
     *   确认必须是**显式的一次点击**。如果做成参数，模型自己在下一轮里把 confirmed 写成 true
     *   就等于自批自准，人工确认形同虚设。客户端点确认 → 单独调这个接口 → 参数原样回传。
     *
     * @param toolName 工具名
     * @param args     模型当时给出的那份参数（前端原样带回，不重新生成）
     * @return ok / answer / data
     */
    Map<String, Object> executeConfirmedTool(String toolName, Map<String, Object> args);
}
