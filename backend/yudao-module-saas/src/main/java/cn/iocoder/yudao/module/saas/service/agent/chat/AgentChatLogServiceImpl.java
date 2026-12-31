/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.chat;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentChatMessageDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentChatSessionDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentChatMessageMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentChatSessionMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 对话日志写入实现
 *
 * 三条刻意的取舍：
 *   1. **不抛业务异常**：所有「数据不合法」都退化成「不写 / 开新会话」。
 *      调用方仍然 try-catch，双保险 —— 这是旁路，不是主流程的一部分。
 *   2. **tenant 取上下文而非入参**：web 请求一定带租户，不给自己留「调用方忘了传」的口子。
 *   3. **归属校验是静默的**：传了别人的 sessionId 就开一个新会话，不告诉他「这个 id 存在」，
 *      避免用接口探测别人的会话编号。
 */
@Slf4j
@Service
public class AgentChatLogServiceImpl implements AgentChatLogService {

    /** 会话标题长度：列表一行放得下，再长也是省略号 */
    private static final int TITLE_MAX = 40;

    @Resource
    private AgentChatSessionMapper agentChatSessionMapper;
    @Resource
    private AgentChatMessageMapper agentChatMessageMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long appendUserMessage(Long sessionId, Integer source, String content, Long userId) {
        if (userId == null || StrUtil.isBlank(content)) {
            return sessionId;
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        int src = source == null ? SOURCE_AGENT : source;

        AgentChatSessionDO session = sessionId == null ? null : agentChatSessionMapper.selectById(sessionId);
        if (session != null && (!Objects.equals(session.getUserId(), userId)
                || !Objects.equals(session.getSource(), src))) {
            // 不是自己的会话（或来源对不上）：开新会话，不复用、不报错、不提示该 id 是否存在
            session = null;
        }
        if (session == null) {
            session = new AgentChatSessionDO();
            session.setTenantId(tenantId);
            session.setUserId(userId);
            session.setSource(src);
            session.setTitle(titleOf(content));
            session.setLastTime(LocalDateTime.now());
            session.setMsgCount(0);
            session.setDeleted(0);
            session.setCreateTime(LocalDateTime.now());
            session.setUpdateTime(LocalDateTime.now());
            agentChatSessionMapper.insert(session);
        }

        insertMessage(tenantId, session.getId(), userId, src, ROLE_USER, content, null, null, null);
        touchSession(session.getId());
        return session.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void appendAssistantMessage(Long sessionId, Integer source, String content,
                                       List<?> toolSteps, List<?> refs, Integer costMs, Long userId) {
        if (sessionId == null || userId == null || StrUtil.isBlank(content)) {
            return;
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        AgentChatSessionDO session = agentChatSessionMapper.selectById(sessionId);
        if (session == null || !Objects.equals(session.getUserId(), userId)) {
            return;
        }
        insertMessage(tenantId, sessionId, userId,
                source == null ? session.getSource() : source,
                ROLE_ASSISTANT, content, toJson(toolSteps), toJson(refs), costMs);
        touchSession(sessionId);
    }

    @Override
    public void bindSession(Long sessionId, Long customerId, Long projectId, Long deptId, Long userId) {
        if (sessionId == null || userId == null || (customerId == null && projectId == null)) {
            return;
        }
        AgentChatSessionDO session = agentChatSessionMapper.selectById(sessionId);
        if (session == null || !Objects.equals(session.getUserId(), userId)) {
            return;
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (session.getTenantId() != null && !Objects.equals(session.getTenantId(), tenantId)) {
            return;
        }
        agentChatSessionMapper.update(null, new LambdaUpdateWrapper<AgentChatSessionDO>()
                .eq(AgentChatSessionDO::getId, sessionId)
                .eq(AgentChatSessionDO::getUserId, userId)
                .set(customerId != null, AgentChatSessionDO::getCustomerId, customerId)
                .set(projectId != null, AgentChatSessionDO::getProjectId, projectId)
                .set(deptId != null, AgentChatSessionDO::getDeptId, deptId));
    }

    // ==================== 内部实现 ====================

    private void insertMessage(Long tenantId, Long sessionId, Long userId, Integer source, int role,
                               String content, String toolStepsJson, String refsJson, Integer costMs) {
        AgentChatMessageDO message = new AgentChatMessageDO();
        message.setTenantId(tenantId);
        message.setSessionId(sessionId);
        message.setUserId(userId);
        message.setSource(source);
        message.setRole(role);
        message.setContent(content);
        message.setToolSteps(toolStepsJson);
        message.setRefs(refsJson);
        message.setCostMs(costMs);
        message.setDeleted(0);
        // 显式写 create_time：同一次请求里「提问」和「回答」常常落在同一毫秒，
        // 靠库默认值会让两条消息的时间完全相同，排序退化成按 id 猜。
        message.setCreateTime(LocalDateTime.now());
        agentChatMessageMapper.insert(message);
    }

    /**
     * 刷会话的最后活跃时间与消息数
     *
     * msg_count 用 setSql 自增而不是「先读再写」：并发提问时读改写会丢计数。
     */
    private void touchSession(Long sessionId) {
        LocalDateTime now = LocalDateTime.now();
        agentChatSessionMapper.update(null, new LambdaUpdateWrapper<AgentChatSessionDO>()
                .eq(AgentChatSessionDO::getId, sessionId)
                .set(AgentChatSessionDO::getLastTime, now)
                .set(AgentChatSessionDO::getUpdateTime, now)
                .setSql("msg_count = msg_count + 1"));
    }

    /** 标题取首条提问前 40 字；换行压成空格，否则列表里会撑成两行 */
    private static String titleOf(String content) {
        String oneLine = content.replaceAll("\\s+", " ").trim();
        return StrUtil.maxLength(oneLine, TITLE_MAX);
    }

    /** 空集合存 null 而不是 "[]"：省空间，也避免前端把空数组渲染成「有工具步骤」 */
    private static String toJson(List<?> list) {
        return list == null || list.isEmpty() ? null : JsonUtils.toJsonString(list);
    }

}
