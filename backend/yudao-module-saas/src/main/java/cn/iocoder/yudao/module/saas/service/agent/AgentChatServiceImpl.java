/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.DeptTreeRespVO;
import cn.iocoder.yudao.module.saas.service.system.DeptTreeService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchCalendarRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentLlmConfigDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentLlmConfigMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.service.agent.chat.AgentChatLogService;
import cn.iocoder.yudao.module.saas.service.customer.CustomerContextService;
import cn.iocoder.yudao.module.saas.service.customer.QaArchiveService;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
import cn.iocoder.yudao.module.saas.service.stats.WorkbenchService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 助手实现：上下文注入 + OpenAI 兼容协议
 *
 * 关键取舍见 {@link AgentChatService} 的注释：**只读问答，不给模型写权限**。
 */
@Slf4j
@Service
public class AgentChatServiceImpl implements AgentChatService {

    /** 历史消息最多回传多少条：多了会挤掉上下文，且费用按 token 算 */
    private static final int MAX_HISTORY = 8;

    /** 注入上下文的字符上限：超出直接截断，宁可少信息也不要超模型上下文 */
    private static final int MAX_CONTEXT_CHARS = 6000;

    /**
     * 工具使用硬规则：无条件追加到系统提示词（自定义 systemPrompt 也要带）。
     *
     * <p>两条都是实测踩出来的：
     * ① 有歧义时模型不去反问，而是连查 6 轮无关数据，轮次烧完只能答「请说得更具体」；
     * ② 结果被截断后模型把片段当全集，编出与库里完全不符的分布。
     */
    private static final String TOOL_USAGE_RULES = """

            ## 参数不明确时：先反问，不要瞎查

            当写操作（下发场景、控制设备、新建客户/凭证）缺少必需参数，或名称有歧义（如同时存在"回家模式·三居""回家模式·两居"）：
            1. **用一句话反问用户**，把候选列出来让他选，例如「有两个回家模式：回家模式·三居 / 回家模式·两居，执行哪一个？」
            2. **不要**为了确认去查项目、设备、户型图、客户等无关数据 —— 那是浪费轮次，而且查完仍然不知道选哪个
            3. 一旦从用户回复或查询结果里拿到了明确的 sceneId / deviceId / instanceId，**立即调用写工具**，不要再做多余查询

            写操作工具返回"等待确认"是正常的（前端会弹确认框），不是失败，不要因为看到 pending 就重新查一遍。

            ## 数量用 total，不要数 list

            查询工具返回的 total 是**真实总数**，list 可能只是其中一页。回答"多少个"时用 total，
            不要数 list 的长度，也不要基于 list 推算分布；list 被截断时更不要拿片段当全集。

            ## 知识库：涉及资料/标准/政策，先查 kb.search

            凡是问「你们的……是什么」「标准/流程/政策/参数怎么写」这类**文档里才有**的问题，
            先调 kb.search；不要用常识替代公司资料，也不要因为业务表里查不到就回答「没有接口」。

            - 返回 `total=0`：直接说「资料里没有这条」，可以补一句「需要的话我去问一下」，
              禁止根据行业惯例补写具体数字、参数、承诺。
            - 返回 `score < 0.45`：只能当线索引用，措辞用「资料里似乎提到……建议核实」。
            - 返回正常：回答里带上文档名，方便用户回查；同一轮不要对同一 query 重复检索。
            """;

    @Resource
    private AgentLlmConfigMapper agentLlmConfigMapper;
    @Resource
    private WorkbenchService workbenchService;
    @Resource
    private DeptTreeService deptTreeService;
    @Resource
    private AgentLlmClient llmClient;
    @Resource
    private AgentChatToolService toolService;
    @Resource
    private AgentChatLoop chatLoop;
    /** 对话日志：旁路写入，任何异常都在调用处吞掉 */
    @Resource
    private AgentChatLogService agentChatLogService;
    /** 分钟级限流：防止单个账号把模型额度/连接打满 */
    @Resource
    private AgentChatRateLimiter chatRateLimiter;
    @Resource
    private CustomerContextService customerContextService;
    @Resource
    private QaArchiveService qaArchiveService;
    @Resource
    private ProjectService projectService;
    @Resource
    private CustomerMapper customerMapper;

    @Override
    public Map<String, Object> getStatus() {
        Map<String, Object> result = new LinkedHashMap<>();
        AgentLlmConfigDO config = loadConfig();
        // 本地部署（Ollama / vLLM / LM Studio / mlx）不需要 API Key ——
        // 一刀切要求 apiKey 会让用户配好本地模型后仍看到「不可用」，白折腾一场。
        boolean needApiKey = config != null && !"local".equals(config.getDeployType());
        boolean configured = config != null
                && Boolean.TRUE.equals(config.getEnabled())
                && (!needApiKey || notBlank(config.getApiKey()))
                && notBlank(config.getBaseUrl())
                && notBlank(config.getModel());
        /*
         * 配置齐全 ≠ 能用。必须真探测一次。
         *
         * 实测踩过：默认模型指向本机 11434（Ollama 没启动），
         * 状态接口照样返回 available=true，用户提第一个问题才看到 Connection refused ——
         * 界面上写着「可用」，实际是假的，比直接说不可用更误导。
         */
        boolean reachable = configured && llmClient.reachable(config);
        boolean available = configured && reachable;
        result.put("available", available);
        result.put("configured", configured);
        result.put("reachable", reachable);
        result.put("model", config == null ? null : config.getModel());
        result.put("configName", config == null ? null : config.getName());
        result.put("provider", config == null ? null : config.getProvider());
        result.put("deployType", config == null ? null : config.getDeployType());
        List<String> scoped = parseAllowedTools(config);
        result.put("allowedTools", scoped);
        result.put("scopeLimited", !scoped.isEmpty());
        if (!available) {
            String reason;
            if (config == null) {
                reason = "还没有模型配置";
            } else if (!Boolean.TRUE.equals(config.getEnabled())) {
                reason = "模型配置处于关闭状态";
            } else if (!configured) {
                reason = describeMissing(config, needApiKey);
            } else {
                reason = "模型服务连不上（" + nullToEmpty(config.getBaseUrl()) + "）"
                        + (llmClient.lastProbeError() == null ? "" : "：" + llmClient.lastProbeError());
            }
            result.put("reason", reason);
            result.put("hint", "到「Agent 授权 › 大模型配置」新增或启用一个模型（支持 DeepSeek/通义/月之暗面/智谱/OpenAI，"
                    + "也支持本地 Ollama/vLLM/mlx），填好接口地址与 Key 后点「测试连接」即可");
            // 结构化引导：用户第一次提问时直接看到「怎么配 + 默认能读什么 + 不能做什么」
            result.put("guide", AgentChatGuide.build());
        }
        return result;
    }

    @Override
    public Map<String, Object> chat(String message, List<Map<String, Object>> history, Long sessionId) {
        return chat(message, history, sessionId, null, null);
    }

    @Override
    public Map<String, Object> chat(String message, List<Map<String, Object>> history, Long sessionId,
                                    Long customerId, Long projectId) {
        Map<String, Object> result = new LinkedHashMap<>();
        long startMillis = System.currentTimeMillis();
        /*
         * 限流放在最前面：模型不可用、参数为空时也照样计数，
         * 否则「反复发空消息」可以绕过限流白占连接与日志。
         */
        Long chatUserId = SecurityFrameworkUtils.getLoginUserId();
        if (!chatRateLimiter.tryAcquire(TenantContextHolder.getTenantId(), chatUserId)) {
            result.put("ok", false);
            result.put("message", "提问太频繁，请稍后再试（每分钟最多 "
                    + chatRateLimiter.getPerMinute() + " 次）");
            return result;
        }
        AgentLlmConfigDO config = loadConfig();
        Map<String, Object> status = getStatus();
        if (!Boolean.TRUE.equals(status.get("available"))) {
            result.put("ok", false);
            result.put("message", status.get("reason") + "：" + status.get("hint"));
            result.put("guide", AgentChatGuide.build());
            /*
             * 模型不可用也要留痕：客户打电话说「你们那个助手用不了」时，必须能查到他当时问了什么。
             * 这里不能因为 early-return 就跳过日志 —— 恰恰是异常路径最需要证据。
             * reason 里只有接口地址与探测错误（Key 从不进 reason），可以直接落库。
             */
            if (notBlank(message)) {
                try {
                    Long uid = SecurityFrameworkUtils.getLoginUserId();
                    Long sid = agentChatLogService.appendUserMessage(
                            sessionId, AgentChatLogService.SOURCE_AGENT, message, uid);
                    agentChatLogService.appendAssistantMessage(sid, AgentChatLogService.SOURCE_AGENT,
                            "（助手暂时不可用：" + failureReasonOf(status, config) + "）", null, null, 0, uid);
                    // 回传会话编号：模型恢复后用户重问，历史里还是一段完整对话
                    result.put("sessionId", sid);
                } catch (Exception e) {
                    // 落库失败只 warn：日志是旁路，不能反过来把「不可用」这个结论也变成异常
                    log.warn("[chat][模型不可用时的日志落库失败]", e);
                }
            }
            return result;
        }
        if (!notBlank(message)) {
            result.put("ok", false);
            result.put("message", "问题不能为空");
            return result;
        }

        String context = buildContext();
        // 绑定客户/项目：注入客户 360 上下文（档案 + 项目 + 接待语音转写 + 需求 + 历史问答归档）
        Long archiveCustomerId = customerId;
        Long archiveProjectId = projectId;
        if (archiveCustomerId == null && archiveProjectId != null) {
            try {
                ProjectDO project = projectService.getProject(archiveProjectId);
                if (project != null) archiveCustomerId = project.getCustomerId();
            } catch (Exception e) {
                log.warn("[chat][按项目反推客户失败，跳过客户上下文] projectId={} err={}", archiveProjectId, e.getMessage());
            }
        }
        if (archiveCustomerId != null || archiveProjectId != null) {
            try {
                String customerCtx = customerContextService.buildPromptText(archiveCustomerId, archiveProjectId);
                if (notBlank(customerCtx)) {
                    context = context + customerCtx;
                    int limit = MAX_CONTEXT_CHARS + 3000;
                    if (context.length() > limit) {
                        context = context.substring(0, limit) + "\n…（已截断）";
                    }
                }
            } catch (Exception e) {
                log.warn("[chat][客户上下文注入失败，按通用上下文继续] customerId={} err={}", archiveCustomerId, e.getMessage());
            }
        }
        List<Map<String, Object>> messages = new ArrayList<>();
        List<String> scoped = parseAllowedTools(config);
        messages.add(Map.of("role", "system", "content", buildSystemPrompt(config, context)));
        if (history != null) {
            int from = Math.max(0, history.size() - MAX_HISTORY);
            /*
             * 只认 role 和 content，其余字段（前端会带 steps / pending）一律无视。
             *
             * 踩过的坑：VO 原来是 Map<String,String>，前端把带 steps 数组的消息整条塞进 history，
             * Jackson 反序列化直接抛 Cannot deserialize String from Array，接口 500，
             * 用户看到的是「请求失败：系统异常」，而日志里只有一条 JSON parse error。
             */
            for (Map<String, Object> one : history.subList(from, history.size())) {
                String role = asText(one.get("role"));
                String content = asText(one.get("content"));
                if (notBlank(role) && notBlank(content)) {
                    messages.add(Map.of("role", role, "content", content));
                }
            }
        }
        messages.add(Map.of("role", "user", "content", message));

        /*
         * 工具交给模型自己决定用不用：能查库存、查客户、查项目、控设备、登记收支等 9 个能力。
         * 白名单来自模型配置的 allowedTools —— 那是「这个模型被允许碰哪些板块」的边界，
         * 空表示全部开放。写操作会挂起等用户确认，不会自己就执行。
         */
        List<Map<String, Object>> tools = toolService.buildTools(scoped);

        try {
            AgentChatLoop.LoopResult loopResult = chatLoop.run(config, messages, tools);
            String answer = loopResult.answer();
            if (!notBlank(answer)) {
                result.put("ok", false);
                result.put("message", "模型没有返回内容，原始响应："
                        + AgentLlmClient.brief(loopResult.rawWhenEmpty()));
                // 即便没有正文，也已经查过数据了 —— 把过程带回去，前端能显示「查了但没结论」
                result.put("steps", loopResult.steps());
                return result;
            }
            result.put("ok", true);
            result.put("answer", answer);
            result.put("model", config.getModel());
            result.put("contextChars", context.length());
            result.put("steps", loopResult.steps());
            if (!loopResult.pending().isEmpty()) {
                result.put("pending", loopResult.pending());
            }
            /*
             * 对话日志：失败不影响回答。
             * 日志是附加能力，不能成为新的故障点 —— 落库挂了最多丢一条历史，
             * 但如果让它把已生成的答案吞掉，用户就白等几十秒。
             */
            try {
                Long uid = SecurityFrameworkUtils.getLoginUserId();
                // 传 null 时内部会新建会话；传了别人的 id 时也会退回新建，并返回真正的会话编号
                Long sid = agentChatLogService.appendUserMessage(
                        sessionId, AgentChatLogService.SOURCE_AGENT, message, uid);
                agentChatLogService.appendAssistantMessage(sid, AgentChatLogService.SOURCE_AGENT, answer,
                        loopResult.steps(), kbRefsOf(loopResult.steps()),
                        (int) Math.min(Integer.MAX_VALUE, System.currentTimeMillis() - startMillis), uid);
                // 回传给前端：后续提问带上它，才能续在同一个会话里
                result.put("sessionId", sid);
                // 绑定客户/项目：会话打标 + 问答落归档，项目负责人长期可见、可溯源
                if (archiveCustomerId != null || archiveProjectId != null) {
                    try {
                        Long deptId = resolveDeptId(archiveCustomerId, archiveProjectId);
                        agentChatLogService.bindSession(sid, archiveCustomerId, archiveProjectId, deptId, uid);
                        List<Map<String, Object>> refs = kbRefsOf(loopResult.steps());
                        Long archiveId = qaArchiveService.archiveQa(archiveCustomerId, archiveProjectId, null,
                                QaArchiveService.SOURCE_CHAT, sid, message, answer,
                                refs == null ? null : JsonUtils.toJsonString(refs), uid, deptId);
                        result.put("archived", archiveId != null);
                        if (archiveId != null) {
                            result.put("archiveId", archiveId);
                        }
                    } catch (Exception e) {
                        log.warn("[chat][问答归档失败，不影响回答]", e);
                        result.put("archived", false);
                    }
                }
            } catch (Exception e) {
                log.warn("[chat][对话日志落库失败，不影响回答]", e);
            }
            return result;
        } catch (Exception e) {
            // 不吞异常：密钥错、额度不足、模型名错，用户都要看到原文才能自查
            log.warn("[chat] 调用模型失败: {}", e.getMessage());
            // 调用失败说明缓存里的「可达」可能是假的，下次状态查询重新探
            llmClient.invalidateProbe();
            result.put("ok", false);
            result.put("message", "调用模型失败：" + AgentLlmClient.brief(e.getMessage()));
            return result;
        }
    }

    @Override
    public Map<String, Object> executeConfirmedTool(String toolName, Map<String, Object> args) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (!notBlank(toolName)) {
            result.put("ok", false);
            result.put("message", "工具名不能为空");
            return result;
        }
        /*
         * 二次校验白名单，不能只靠前端。
         * 前端可能被改，也可能有人直接调接口 —— 确认执行这条路同样要守模型配置里的板块边界。
         */
        List<String> scoped = parseAllowedTools(loadConfig());
        if (!scoped.isEmpty() && !scoped.contains(toolName)) {
            result.put("ok", false);
            result.put("message", "当前模型没有开放「" + toolName + "」这个板块");
            return result;
        }
        if (!toolService.supports(toolName)) {
            result.put("ok", false);
            result.put("message", "工具不存在：" + toolName);
            return result;
        }
        try {
            var toolResult = toolService.execute(toolName, args);
            result.put("ok", true);
            result.put("answer", "已执行「" + toolService.labelOf(toolName) + "」。"
                    + (toolResult.getBizId() == null ? "" : "业务编号 " + toolResult.getBizId()));
            result.put("data", toolResult.getData());
            return result;
        } catch (Exception e) {
            log.warn("[executeConfirmedTool][tool({}) 执行失败: {}]", toolName, e.getMessage());
            result.put("ok", false);
            result.put("message", "执行失败：" + AgentLlmClient.brief(e.getMessage()));
            return result;
        }
    }

    // ==================== 对话日志 ====================

    /** 归档归属门店：优先客户，其次项目，最后当前登录人部门 */
    private Long resolveDeptId(Long customerId, Long projectId) {
        try {
            if (customerId != null) {
                CustomerDO c = customerMapper.selectById(customerId);
                if (c != null) {
                    // v1.1.2：跨部门客户不作为归档归属；越权/空部门走异常分支，回退登录人部门
                    DeptScopeUtils.assertSameDept(c.getDeptId());
                    if (c.getDeptId() != null) return c.getDeptId();
                }
            }
            if (projectId != null) {
                ProjectDO p = projectService.getProject(projectId);
                if (p != null && p.getDeptId() != null) return p.getDeptId();
            }
        } catch (Exception e) {
            log.warn("[resolveDeptId] 读取归档门店失败: {}", e.getMessage());
        }
        return SecurityFrameworkUtils.getLoginUserDeptId();
    }

    /**
     * 落库用的失败原因：status.reason 只含接口地址与探测错误，正常情况没有 Key；
     * 但仍抹掉一次 —— Key 的明文不进库是硬约束，宁可多这四行。
     */
    private static String failureReasonOf(Map<String, Object> status, AgentLlmConfigDO config) {
        String reason = nullToEmpty(asText(status.get("reason")));
        String apiKey = config == null ? null : config.getApiKey();
        return notBlank(apiKey) ? reason.replace(apiKey, "***") : reason;
    }

    /**
     * 从工具步骤里还原 agent 的引用来源
     *
     * <p>agent 的引用不在 steps 的结构化字段里，只在 kb.search 那一步的 note 上
     * （note 由 {@code AgentChatLoop#noteOf} 拼成「命中 N 条：文档A、文档B」）。
     * 这里把它拆回 [{title, content, score}] —— <b>不回捞库、也不重跑一次检索</b>：
     * 重跑要多一次 embedding 调用，纯属浪费。
     *
     * <p>拆不出来（note 是「完成」「无命中」，或有人改了 note 的格式）就整体返回 null，
     * 不硬造一条指向不明文档的假引用 —— 历史里显示错误的出处比不显示更糟。
     */
    private static List<Map<String, Object>> kbRefsOf(List<Map<String, Object>> steps) {
        if (steps == null || steps.isEmpty()) {
            return null;
        }
        List<Map<String, Object>> refs = new ArrayList<>();
        for (Map<String, Object> step : steps) {
            if (!"kb.search".equals(asText(step.get("tool"))) || !Boolean.TRUE.equals(step.get("ok"))) {
                continue;
            }
            String note = asText(step.get("note"));
            int sep = note.indexOf('：');
            if (sep <= 0 || sep == note.length() - 1) {
                continue;
            }
            for (String part : note.substring(sep + 1).split("、")) {
                String title = part.trim();
                if (title.isEmpty()) {
                    continue;
                }
                Map<String, Object> ref = new LinkedHashMap<>();
                ref.put("title", title);
                // score 在 note 里没有保留：宁可空着，也不拿平均分/最高分糊一个假的
                ref.put("content", "");
                ref.put("score", null);
                refs.add(ref);
            }
        }
        return refs.isEmpty() ? null : refs;
    }

    // ==================== 上下文 ====================

    /**
     * 把当前经营看板的数据拼成一段文本交给模型
     *
     * 为什么不给模型开放查询工具：见接口注释。这里的数据量很小（几十行），
     * 一次注入足够回答「今天先做什么 / 本月怎么样 / 哪些项目拖期」这类问题。
     */
    private String buildContext() {
        StringBuilder sb = new StringBuilder();
        sb.append("今天是 ").append(LocalDate.now()).append("。下面是当前经营看板的实时数据：\n");
        appendDeptContext(sb);

        try {
            StatsWorkbenchRespVO wb = workbenchService.getWorkbench();
            if (wb != null && wb.getToday() != null) {
                StatsWorkbenchRespVO.Today t = wb.getToday();
                sb.append("\n【今日】")
                        .append("成交额 ").append(money(t.getDealAmount())).append("；")
                        .append("回款 ").append(money(t.getReceiptAmount())).append("；")
                        .append("新客户 ").append(t.getNewCustomers()).append(" 个；")
                        .append("新工单 ").append(t.getNewTickets()).append(" 个\n");
            }
            if (wb != null && wb.getMonth() != null) {
                StatsWorkbenchRespVO.Month m = wb.getMonth();
                sb.append("【本月】")
                        .append("签约 ").append(money(m.getSignAmount())).append("；")
                        .append("回款 ").append(money(m.getReceiptAmount()));
                if (m.getTargetRate() != null) {
                    sb.append("；目标达成率 ").append(m.getTargetRate()).append("%");
                }
                sb.append("\n");
            }
            if (wb != null && wb.getAlerts() != null && !wb.getAlerts().isEmpty()) {
                sb.append("\n【风险预警】\n");
                for (StatsWorkbenchRespVO.Alert a : wb.getAlerts()) {
                    sb.append("- ").append(a.getTitle()).append(" ").append(nullToEmpty(a.getContent())).append("\n");
                }
            }
            if (wb != null && wb.getProjects() != null && !wb.getProjects().isEmpty()) {
                sb.append("\n【在建项目】\n");
                for (StatsWorkbenchRespVO.ProjectRow p : wb.getProjects()) {
                    sb.append("- ").append(p.getName()).append("（进度 ").append(p.getProgress()).append("%）\n");
                }
            }
        } catch (Exception e) {
            log.warn("[buildContext] 工作台数据取失败，跳过: {}", e.getMessage());
        }

        try {
            WorkbenchCalendarRespVO cal = workbenchService.getCalendar(null, null);
            if (cal != null && cal.getDays() != null && !cal.getDays().isEmpty()) {
                sb.append("\n【本月日程】共 ").append(cal.getTotal()).append(" 项\n");
                for (WorkbenchCalendarRespVO.DayVO day : cal.getDays()) {
                    sb.append("- ").append(day.getDate()).append("：");
                    List<String> titles = new ArrayList<>();
                    for (WorkbenchCalendarRespVO.ItemVO item : day.getItems()) {
                        titles.add(item.getTitle());
                        if (titles.size() >= 5) {
                            titles.add("等 " + day.getCount() + " 项");
                            break;
                        }
                    }
                    sb.append(String.join("、", titles)).append("\n");
                }
            }
        } catch (Exception e) {
            log.warn("[buildContext] 日程数据取失败，跳过: {}", e.getMessage());
        }

        String text = sb.toString();
        return text.length() > MAX_CONTEXT_CHARS ? text.substring(0, MAX_CONTEXT_CHARS) + "\n…（已截断）" : text;
    }

    /**
     * 把「当前用户所属部门 + 可记账门店」补进上下文。
     *
     * <p>为什么必须：finance.voucher / customer.create 都要 deptId，而模型原来拿不到。
     * 实测「记一笔支出 66 元」时，模型查了 7 次数据（客户/项目/设备/库存）才反推出
     * 「现有 101、102 两个门店」——问了 46 秒，体验上跟卡死没区别。
     * 把门店清单直接写进上下文后，这一步不再需要反推。
     *
     * <p>为什么不直接给 admin 挂一个门店：admin 是平台管理员，挂在任何一个门店
     * 都会污染组织模型；而且多门店时挂一个就是「默认记错店」。
     * 正确做法是把「他属于哪个部门」和「有哪些门店可选」如实告诉模型，让它自己判断该不该问。
     */
    private void appendDeptContext(StringBuilder sb) {
        try {
            List<DeptTreeRespVO> tree = deptTreeService.getDeptTree();
            if (tree == null || tree.isEmpty()) {
                return;
            }
            // 业务门店 = 根部门（租户级「智能空间平台平台」）的直接子级；根本身不能记账
            List<DeptTreeRespVO> stores = new ArrayList<>();
            for (DeptTreeRespVO root : tree) {
                if (root.getChildren() != null && !root.getChildren().isEmpty()) {
                    stores.addAll(root.getChildren());
                }
            }
            if (!stores.isEmpty()) {
                sb.append("\n【可记账门店】（财务记账、新建客户要填 deptId，只能从下面选，不要猜）\n");
                for (DeptTreeRespVO store : stores) {
                    sb.append("- ").append(store.getId()).append(" ").append(store.getName()).append("\n");
                }
            }
            Long myDeptId = SecurityFrameworkUtils.getLoginUserDeptId();
            if (myDeptId != null) {
                boolean isStore = stores.stream().anyMatch(x -> myDeptId.equals(x.getId()));
                sb.append("\n【当前用户】所属部门 ").append(myDeptId)
                        .append(isStore
                                ? "（是业务门店，记账/建客户默认用它，不用再问）"
                                : "（不是业务门店，记账/建客户前必须先问用户选哪个门店）")
                        .append("\n");
            }
        } catch (Exception e) {
            log.warn("[buildContext] 门店上下文取失败，跳过: {}", e.getMessage());
        }
    }

    private String buildSystemPrompt(AgentLlmConfigDO config, String context) {
        String base = notBlank(config.getSystemPrompt())
                ? config.getSystemPrompt()
                : """
                  你是装饰装修公司的经营助手，帮管理者看懂数据、安排工作、处理日常事务。
                  规则：
                  1. 需要具体数据时先调用工具查，不要凭印象答；工具没给你的数据，直接说「当前没有这项数据」，不要编。
                  2. 回答用中文，简短分点，最多 5 点，不要客套话。
                  3. 涉及金额就带单位（元/万元），涉及时间就说清是哪天。
                  4. 控制设备、下发场景、登记收支这类会改变现场或账目的操作，系统会要求用户确认；
                     这类请求你说明「已准备执行」即可，不要说「已经完成」。
                  5. 删除类操作你没有权限，也不要假装能做。
                  """;
        // 模型被限定了可操作板块时，把范围写进提示词：模型自己知道边界，才不会承诺做不到的事
        List<String> scoped = parseAllowedTools(config);
        if (!scoped.isEmpty()) {
            base = base + "\n6. 本次只开放这些板块：" + String.join("、", scoped)
                    + "；范围之外的请求要明确说做不到。";
        }
        // 工具使用规则无条件追加：这是踩过坑的硬约束，不能因为租户自定义了 systemPrompt 就丢
        return base + TOOL_USAGE_RULES + "\n\n" + context;
    }

    /** 说清到底缺哪一项，比「缺少 apiKey / baseUrl / model」有用 */
    private static String describeMissing(AgentLlmConfigDO config, boolean needApiKey) {
        List<String> missing = new java.util.ArrayList<>();
        if (!notBlank(config.getBaseUrl())) {
            missing.add("接口地址");
        }
        if (!notBlank(config.getModel())) {
            missing.add("模型名");
        }
        if (needApiKey && !notBlank(config.getApiKey())) {
            missing.add("API Key");
        }
        return missing.isEmpty() ? "配置不完整" : "还缺少：" + String.join("、", missing);
    }

    /** 解析配置里的可操作板块（JSON 数组），坏数据当作「不限制」而不是抛错 */
    private List<String> parseAllowedTools(AgentLlmConfigDO config) {
        if (config == null || !notBlank(config.getAllowedTools())) {
            return List.of();
        }
        try {
            List<String> list = JsonUtils.parseArray(config.getAllowedTools(), String.class);
            return list == null ? List.of() : list;
        } catch (Exception e) {
            log.warn("[parseAllowedTools] 解析失败，按不限制处理: {}", e.getMessage());
            return List.of();
        }
    }

    // ==================== 工具 ====================

    /**
     * 取当前该用的模型配置。
     *
     * 优先级：默认且启用 > 任一启用 > 任意一条（最后这个只为了让状态接口能说清「为什么不可用」）。
     * 多模型上线后不能再「取第一条」—— 那样用户设了默认也没用。
     *
     * 不用 selectOne：MP + PG 下 selectOne 有 statement closed 的历史问题，统一 selectList + LIMIT 1。
     */
    private AgentLlmConfigDO loadConfig() {
        AgentLlmConfigDO picked = firstOf(true, true);
        if (picked == null) {
            picked = firstOf(true, null);
        }
        if (picked == null) {
            picked = firstOf(null, null);
        }
        return picked;
    }

    /** enabled / isDefault 传 null 表示该条件不加 */
    private AgentLlmConfigDO firstOf(Boolean enabled, Boolean isDefault) {
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<AgentLlmConfigDO> query =
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        if (enabled != null) {
            query.eq("enabled", enabled);
        }
        if (isDefault != null) {
            query.eq("is_default", isDefault);
        }
        List<AgentLlmConfigDO> list = agentLlmConfigMapper.selectList(
                query.orderByDesc("is_default").orderByAsc("id").last("LIMIT 1"));
        return list == null || list.isEmpty() ? null : list.get(0);
    }

    private static String money(BigDecimal v) {
        return v == null ? "0" : v.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() + " 元";
    }

    /** 宽松取字符串：null 当空串，非字符串按字面量转（历史消息里可能混进数字/对象） */
    private static String asText(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }


}
