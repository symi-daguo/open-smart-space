/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.BrandKbAskRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentLlmConfigDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.BrandKbConfigDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentLlmConfigMapper;
import cn.iocoder.yudao.module.saas.service.agent.AgentLlmClient;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_LLM_CONFIG_NOT_EXISTS;

/**
 * 内置知识库问答引擎（provider = "builtin"）
 *
 * 流程：向量检索 → 没命中就直接说没有 → 命中就把资料交给大模型归纳。
 *
 * <h3>为什么「没命中」绝不调模型</h3>
 * 没有资料时让模型「自由发挥」，得到的一定是通顺、自信、且错误的答案 ——
 * 在一份设备手册的问答场景里，这比报错危险得多（用户会照着错误步骤操作设备）。
 * 所以context 为空时直接返回固定话术，一次模型都不调，也不烧 token。
 *
 * <h3>为什么复用 AgentLlmClient 而不是自己写一套</h3>
 * 那个类已经把 12 家 OpenAI 兼容实现的差异处理过了（思考模型只返回 reasoning、
 * 各家关闭思考的参数名不同、Bearer 空值被网关判 401、Content-Length 缺失触发 411）。
 * 这些都是实测踩出来的坑，重写一遍等于把坑重踩一遍。
 */
@Slf4j
@Component
public class BuiltinKbAnswerEngine implements KbAnswerEngine {

    /** 固定的 provider 标识，与 brand_kb_config.provider 的取值约定一致 */
    public static final String PROVIDER = "builtin";

    /** 检索不到东西时的固定回复 */
    private static final String NO_CONTEXT_ANSWER = "知识库里没有找到相关内容，建议补充文档或换个问法。";

    /** 模型返回空（只有思考、被截断）时的兜底 */
    private static final String EMPTY_ANSWER = "模型没有返回有效内容，请稍后重试。";

    /**
     * 系统提示词
     *
     * 四句话对应四个已知失败模式：
     *   ① 不限定范围 → 模型用训练数据里的通用知识作答，看着对、和你们的设备不符；
     *   ② 不要求「没有就说没有」→ 模型强行拼凑；
     *   ③ 不说「引用资料里的说法」→ 模型改写成自己的话，现场人员没法核对；
     *   ④ 不限制格式 → 输出一大段 Markdown 表格，前端气泡里挤成一坨。
     */
    private static final String SYSTEM_PROMPT = """
            你是设备厂商的技术支持助手。请严格按以下要求回答：
            1. 只依据用户提供的「资料」回答，资料里没有的内容就说「资料中没有提到」，不要用你自己的知识补充；
            2. 回答要具体、可执行（步骤、参数、判断条件），不要泛泛而谈；
            3. 尽量沿用资料里的说法和术语，方便用户回原文核对；
            4. 用简洁的中文回答，不要输出 Markdown 表格。""";

    @Resource
    private KbRetrieveService kbRetrieveService;

    @Resource
    private AgentLlmConfigMapper agentLlmConfigMapper;

    @Resource
    private AgentLlmClient agentLlmClient;

    @Override
    public boolean supports(String provider) {
        return PROVIDER.equalsIgnoreCase(StrUtil.nullToEmpty(provider));
    }

    @Override
    public BrandKbAskRespVO ask(BrandKbConfigDO cfg, String query) {
        long start = System.currentTimeMillis();
        Long tenantId = resolveTenantId(cfg);

        KbRetrieveService.RetrievalResult retrieval =
                kbRetrieveService.retrieve(tenantId, cfg.getBrandId(), query);

        BrandKbAskRespVO resp = new BrandKbAskRespVO();
        resp.setReferences(toReferences(retrieval.hits()));
        // 无命中也要带上本次实际走的通道（向量/关键词），前端可据此提示当前检索模式
        resp.setRetrievalMode(retrieval.mode());
        resp.setRetrievalModeLabel(modeLabel(retrieval.mode()));

        if (retrieval.isEmpty()) {
            resp.setAnswer(NO_CONTEXT_ANSWER);
            resp.setCostMs(System.currentTimeMillis() - start);
            return resp;
        }

        AgentLlmConfigDO llm;
        try {
            llm = requireDefaultLlm();
        } catch (Exception e) {
            log.warn("[ask][未配置可用大模型 tenantId({}) brandId({}) err({})]",
                    tenantId, cfg.getBrandId(), e.getMessage());
            // 检索已经命中但未配置模型：同样把检索原文还给前端，不能整包报错让已命中的资料丢失
            resp.setAnswer("当前未配置可用的大模型。以下是知识库中检索到的相关内容，供参考：\n\n"
                    + retrieval.context());
            resp.setCostMs(System.currentTimeMillis() - start);
            return resp;
        }
        String answer;
        try {
            answer = agentLlmClient.extractContent(
                    agentLlmClient.chatWithThinkingFallback(llm, buildPayload(llm, retrieval.context(), query)));
        } catch (Exception e) {
            log.warn("[ask][调用大模型失败 tenantId({}) brandId({}) err({})]",
                    tenantId, cfg.getBrandId(), e.getMessage());
            // 资料是检索到了的，模型挂了也把资料还给前端 —— 用户自己看原文比看到一片空白有用
            resp.setAnswer("暂时无法生成答案（模型服务不可用）。以下是知识库中检索到的相关内容，供参考：\n\n"
                    + retrieval.context());
            resp.setCostMs(System.currentTimeMillis() - start);
            return resp;
        }

        resp.setAnswer(StrUtil.blankToDefault(answer, EMPTY_ANSWER));
        resp.setCostMs(System.currentTimeMillis() - start);
        return resp;
    }

    // ==================== 内部实现 ====================

    /**
     * 取本租户默认模型
     *
     * 排序 is_default desc, id asc：有默认的用默认，没有默认就用最早建的那条，
     * 这样「配了模型但从没点过设为默认」的租户也能正常用。
     * 不用 selectOne：MP + PG 下 selectOne 有 statement closed 的历史问题（同 AgentLlmConfigServiceImpl）。
     */
    private AgentLlmConfigDO requireDefaultLlm() {
        List<AgentLlmConfigDO> list = agentLlmConfigMapper.selectList(
                new QueryWrapper<AgentLlmConfigDO>()
                        .eq("enabled", true)
                        .orderByDesc("is_default")
                        .orderByAsc("id")
                        .last("LIMIT 1"));
        if (list.isEmpty()) {
            throw exception(AGENT_LLM_CONFIG_NOT_EXISTS);
        }
        return list.get(0);
    }

    private Map<String, Object> buildPayload(AgentLlmConfigDO llm, String context, String query) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", llm.getModel());
        payload.put("messages", List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", "资料：\n" + context + "\n\n问题：" + query)));
        // temperature 0.3：知识库问答要的是「贴着资料说」，不是创作
        BigDecimal temperature = llm.getTemperature() == null ? BigDecimal.valueOf(0.3) : llm.getTemperature();
        payload.put("temperature", temperature.doubleValue());
        payload.put("max_tokens", llm.getMaxTokens() == null || llm.getMaxTokens() <= 0 ? 1500 : llm.getMaxTokens());
        payload.put("stream", false);
        return payload;
    }

    private List<BrandKbAskRespVO.Reference> toReferences(List<KbRetrieveService.RetrievalResult.Hit> hits) {
        List<BrandKbAskRespVO.Reference> references = new ArrayList<>(hits.size());
        for (KbRetrieveService.RetrievalResult.Hit hit : hits) {
            BrandKbAskRespVO.Reference ref = new BrandKbAskRespVO.Reference();
            ref.setTitle(hit.docName());
            // 正文截到 500 字：前端引用区只展示两行摘要，整块回传会让响应体白白大一倍
            ref.setContent(StrUtil.maxLength(StrUtil.nullToEmpty(hit.content()), 500));
            ref.setKnowledgeTitle(hit.headingPath());
            ref.setScore(hit.score());
            references.add(ref);
        }
        return references;
    }

    private Long resolveTenantId(BrandKbConfigDO cfg) {
        return cfg.getTenantId() != null ? cfg.getTenantId() : TenantContextHolder.getRequiredTenantId();
    }

    /** 检索模式 → 中文展示名；模式为空时返回 null，前端不展示标签 */
    private static String modeLabel(String mode) {
        if ("vector".equals(mode)) {
            return "向量检索";
        }
        if ("keyword".equals(mode)) {
            return "关键词检索";
        }
        if ("hybrid".equals(mode)) {
            return "混合检索";
        }
        return null;
    }
}
