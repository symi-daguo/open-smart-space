/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.chat;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatCalendarItemVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatMessageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatSessionRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentChatMessageDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentChatSessionDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentChatMessageMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentChatSessionMapper;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_CHAT_SESSION_NOT_EXISTS;

/**
 * 对话日志查询实现
 *
 * 数据边界只有一条：**userId 取自登录态**。
 * 前端即使伪造 sessionId，也只会得到「对话记录不存在，或不属于当前账号」。
 */
@Slf4j
@Service
public class AgentChatSessionServiceImpl implements AgentChatSessionService {
    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private ProjectService projectService;


    /** 列表预览长度：一行放得下 */
    private static final int PREVIEW_MAX = 60;

    /** 解析 jsonb 列用；解析失败返回 null，前端按「没有步骤/引用」处理 */
    private static final TypeReference<List<Map<String, Object>>> LIST_OF_MAP =
            new TypeReference<>() {
            };

    @Resource
    private AgentChatSessionMapper agentChatSessionMapper;
    @Resource
    private AgentChatMessageMapper agentChatMessageMapper;

    @Override
    public PageResult<AgentChatSessionRespVO> page(Integer source, LocalDate date, PageParam pageParam) {
        return page(source, date, null, null, pageParam);
    }

    @Override
    public PageResult<AgentChatSessionRespVO> page(Integer source, LocalDate date, Long customerId,
                                                   Long projectId, PageParam pageParam) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long userId = currentUserId();
        if (userId == null) {
            return PageResult.empty();
        }
        PageResult<AgentChatSessionDO> page = agentChatSessionMapper.selectPageByUser(
                pageParam, tenantId, userId, source, date, customerId, projectId);
        List<AgentChatSessionRespVO> list = new ArrayList<>(page.getList().size());
        for (AgentChatSessionDO session : page.getList()) {
            AgentChatSessionRespVO vo = new AgentChatSessionRespVO();
            vo.setId(session.getId());
            vo.setSource(session.getSource());
            vo.setTitle(StrUtil.nullToEmpty(session.getTitle()));
            vo.setLastTime(session.getLastTime());
            vo.setMsgCount(session.getMsgCount() == null ? 0 : session.getMsgCount());
            vo.setCustomerId(session.getCustomerId());
            vo.setProjectId(session.getProjectId());
            vo.setDeptId(session.getDeptId());
            if (session.getCustomerId() != null) {
                try {
                    CustomerDO customer = customerMapper.selectById(session.getCustomerId());
                    if (customer != null) vo.setCustomerName(customer.getName());
                } catch (Exception ignore) { }
            }
            if (session.getProjectId() != null) {
                try {
                    ProjectDO project = projectService.getProject(session.getProjectId());
                    if (project != null) vo.setProjectName(project.getName());
                } catch (Exception ignore) { }
            }
            /*
             * preview 逐条查（LIMIT 1，走 (tenant_id, session_id, create_time) 索引）。
             * 不用 DISTINCT ON 一次取完：这条 SQL 要过租户拦截器的 JSQLParser 改写，
             * 写法越普通越不容易在升级时炸；一页最多 10~20 条，代价可以接受。
             */
            String last = agentChatMessageMapper.selectLastAssistantContent(tenantId, session.getId());
            vo.setPreview(StrUtil.maxLength(StrUtil.nullToEmpty(last), PREVIEW_MAX));
            list.add(vo);
        }
        return new PageResult<>(list, page.getTotal());
    }

    @Override
    public List<AgentChatMessageRespVO> listMessages(Long sessionId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        validateOwned(sessionId, tenantId);
        List<AgentChatMessageDO> messages = agentChatMessageMapper.selectBySession(tenantId, sessionId);
        List<AgentChatMessageRespVO> list = new ArrayList<>(messages.size());
        for (AgentChatMessageDO message : messages) {
            AgentChatMessageRespVO vo = new AgentChatMessageRespVO();
            vo.setId(message.getId());
            vo.setSessionId(message.getSessionId());
            vo.setRole(message.getRole());
            vo.setContent(message.getContent());
            vo.setToolSteps(parseList(message.getToolSteps()));
            vo.setRefs(parseList(message.getRefs()));
            vo.setCostMs(message.getCostMs());
            vo.setCreateTime(message.getCreateTime());
            list.add(vo);
        }
        return list;
    }

    @Override
    public List<AgentChatCalendarItemVO> calendar(String month) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long userId = currentUserId();
        if (userId == null) {
            return List.of();
        }
        YearMonth ym = parseMonth(month);
        LocalDateTime start = ym.atDay(1).atStartOfDay();
        LocalDateTime end = ym.plusMonths(1).atDay(1).atStartOfDay();
        // source 传 0 表示「两个来源都算」：日历回答的是「我这个月用过几次助手」，不必按来源拆开
        List<Map<String, Object>> rows = agentChatMessageMapper.countByDay(tenantId, userId, 0, start, end);
        List<AgentChatCalendarItemVO> list = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            String day = asText(row.get("date"));
            if (StrUtil.isBlank(day)) {
                continue;
            }
            list.add(new AgentChatCalendarItemVO(day, asInt(row.get("cnt"))));
        }
        return list;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSession(Long sessionId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        validateOwned(sessionId, tenantId);
        // 先删消息再删会话：会话是「容器」，先删容器后删子项时，中途失败会留下孤儿消息（查不到也删不掉）
        agentChatMessageMapper.delete(new LambdaQueryWrapperX<AgentChatMessageDO>()
                .eq(AgentChatMessageDO::getSessionId, sessionId));
        agentChatSessionMapper.deleteById(sessionId);
    }

    // ==================== 内部实现 ====================

    private Long currentUserId() {
        return SecurityFrameworkUtils.getLoginUserId();
    }

    /**
     * 校验会话存在且属于当前用户
     *
     * 不存在与不属于同一个人，报同一句话 —— 否则就成了「会话 id 是否存在」的探测接口。
     */
    private AgentChatSessionDO validateOwned(Long sessionId, Long tenantId) {
        AgentChatSessionDO session = sessionId == null ? null : agentChatSessionMapper.selectById(sessionId);
        Long userId = currentUserId();
        if (session == null || userId == null
                || !Objects.equals(session.getUserId(), userId)
                || (session.getTenantId() != null && !Objects.equals(session.getTenantId(), tenantId))) {
            throw exception(AGENT_CHAT_SESSION_NOT_EXISTS);
        }
        return session;
    }

    /** 空/非法 month 一律回退到当月：日历组件不应该因为参数脏就整页报错 */
    private static YearMonth parseMonth(String month) {
        if (StrUtil.isNotBlank(month)) {
            try {
                return YearMonth.parse(month.trim());
            } catch (DateTimeParseException e) {
                log.warn("[calendar][month({}) 格式不对，按当月处理]", month);
            }
        }
        return YearMonth.now();
    }

    private static List<Map<String, Object>> parseList(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        return JsonUtils.parseObjectQuietly(json, LIST_OF_MAP);
    }

    private static String asText(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static int asInt(Object o) {
        if (o instanceof Number number) {
            return number.intValue();
        }
        try {
            return o == null ? 0 : Integer.parseInt(String.valueOf(o));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

}
