/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.kb.vo.*;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentChatMessageDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.BrandKbConfigDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentChatMessageMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.BrandKbConfigMapper;
import cn.iocoder.yudao.module.saas.service.agent.chat.AgentChatLogService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * 品牌知识库：只做「转发 + 解析」，不承载任何知识内容与模型推理。
 *
 * 为什么不把 WeKnora 部署进来：官方要求 4核8G 起步（docreader 带 LibreOffice + Playwright），
 * 而本项目的约束是「不给主项目加太多内存」。所以引擎部署在品牌方/客户侧，
 * 这里只持连接信息并通过 API 转发提问。
 *
 * 为什么读完 SSE 再返回而不是流式透传给前端：
 * 前端拿完整答案就够了（合作伙伴查手册，不是长文创作），
 * 流式透传要处理断连重试、半截答案、多端复用，复杂度不成比例。
 * 代价是首字节慢，用超时兜住（默认 90 秒）。
 */
@Slf4j
@Service
public class BrandKbServiceImpl implements BrandKbService {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration ASK_TIMEOUT = Duration.ofSeconds(90);
    private static final Duration TEST_TIMEOUT = Duration.ofSeconds(8);

    /** 续问检索前缀最多回捞几条 user 提问：3 条足够覆盖「那……呢」的指代，再多会把 embedding 拉偏 */
    private static final int RETRIEVAL_HISTORY_SIZE = 3;

    /** 每条历史提问保留的字数：用户一次粘几千字进去时，不能让它把当前问题稀释掉 */
    private static final int RETRIEVAL_HISTORY_ITEM_MAX = 60;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    @Resource
    // 字段名必须带业务前缀：@Resource 默认按名称注入，
    // 叫 configMapper 会和其它模块的同名字段撞上（启动报 JDK dynamic proxy 注入失败）。
    private BrandKbConfigMapper brandKbConfigMapper;

    /**
     * 可用的问答引擎（目前只有 builtin 一个）
     *
     * 用 List 注入而不是单个 Bean：以后接第二个引擎（外部 WeKnora / 第三方）时不用改这里，
     * 知识库模块关掉时容器里一个实现都没有，单 Bean 注入会让整个服务启动失败；
     * List 注入在无候选时是空集合，可以安全地走 orElseThrow 给出业务提示。
     */
    @Resource
    private List<KbAnswerEngine> answerEngines;

    /** 内置引擎的「测试连接」等价于 embedding 配置自检（它不连外部 HTTP 服务） */
    @Resource
    private KbEmbeddingConfigService kbEmbeddingConfigService;

    /** 对话日志：旁路写入，失败不影响问答（调用处 try-catch） */
    @Resource
    private AgentChatLogService agentChatLogService;

    /** 只用来回捞本会话的历史提问，给续问拼检索前缀；读失败一律退回单轮检索 */
    @Resource
    private AgentChatMessageMapper agentChatMessageMapper;

    // ==================== 配置 CRUD ====================

    @Override
    public PageResult<BrandKbConfigRespVO> getConfigPage(BrandKbConfigPageReqVO reqVO) {
        PageResult<BrandKbConfigDO> page = brandKbConfigMapper.selectPage(reqVO);
        List<BrandKbConfigRespVO> list = page.getList().stream()
                .map(BrandKbServiceImpl::toRespVO).collect(Collectors.toList());
        return new PageResult<>(list, page.getTotal());
    }

    @Override
    public List<BrandKbConfigRespVO> getEnabledConfigs(Long brandId) {
        return brandKbConfigMapper.selectEnabledList(brandId).stream()
                .map(BrandKbServiceImpl::toRespVO).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createConfig(BrandKbConfigSaveReqVO reqVO) {
        validateNameUnique(reqVO.getBrandId(), reqVO.getName(), null);
        // builtin 不需要外部地址与 Key：地址和 Key 都在 kb_embedding_config 里。
        // 这两条校验从 VO 的 @NotBlank 挪到这里，就是为了能按 provider 区分 ——
        // 否则前端内置模式提交的 baseUrl='' / apiKey='' 会在参数绑定或这里被直接拒掉。
        if (!"builtin".equalsIgnoreCase(reqVO.getProvider())) {
            if (StrUtil.isBlank(reqVO.getBaseUrl())) {
                throw exception(KB_CONFIG_BASE_URL_REQUIRED);
            }
            if (StrUtil.isBlank(reqVO.getApiKey())) {
                throw exception(KB_API_KEY_REQUIRED);
            }
        }
        BrandKbConfigDO entity = new BrandKbConfigDO();
        copyToEntity(reqVO, entity, true);
        brandKbConfigMapper.insert(entity);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateConfig(BrandKbConfigSaveReqVO reqVO) {
        BrandKbConfigDO exists = validateExists(reqVO.getId());
        validateNameUnique(reqVO.getBrandId(), reqVO.getName(), reqVO.getId());
        // 编辑时 provider / baseUrl 都可能不传（=不改），必须按「本次生效值」判断：
        // 拿 reqVO.getProvider() 直接判会把「builtin 改个名字」误判成 weknora 并要求填地址。
        String provider = reqVO.getProvider() != null ? reqVO.getProvider() : exists.getProvider();
        if (!"builtin".equalsIgnoreCase(provider)) {
            String baseUrl = reqVO.getBaseUrl() != null ? reqVO.getBaseUrl() : exists.getBaseUrl();
            if (StrUtil.isBlank(baseUrl)) {
                throw exception(KB_CONFIG_BASE_URL_REQUIRED);
            }
            // apiKey 留空在编辑语义里是「不改」，所以这里不校验（已有 Key 继续用）
        }
        copyToEntity(reqVO, exists, false);
        brandKbConfigMapper.updateById(exists);
        // brandId 的清空必须单独走 UpdateWrapper：
        // updateById 用的是 MP 默认字段策略，null 会被跳过 —— 只在实体上 setBrandId(null) 写不进库，
        // 表现就是「点了保存、提示成功、品牌还是原来的」，这类静默失败最难查。
        if (Boolean.TRUE.equals(reqVO.getClearBrandId())) {
            brandKbConfigMapper.update(null, new LambdaUpdateWrapper<BrandKbConfigDO>()
                    .eq(BrandKbConfigDO::getId, reqVO.getId())
                    .set(BrandKbConfigDO::getBrandId, null));
        }
    }

    @Override
    public void deleteConfig(Long id) {
        validateExists(id);
        brandKbConfigMapper.deleteById(id);
    }

    // ==================== 连通性 ====================

    @Override
    public String testConnection(Long id) {
        BrandKbConfigDO cfg = validateExists(id);
        // 内置引擎（pgvector）不连任何外部服务，「测试连接」对它来说等价于
        // 「embedding 配好了没、维度对不对、启没启用」，走本地自检比打空地址更有意义
        if ("builtin".equalsIgnoreCase(cfg.getProvider())) {
            return kbEmbeddingConfigService.check(cfg.getTenantId());
        }
        String base = normalizeBase(cfg.getBaseUrl());
        try {
            HttpResponse<String> health = sendGet(base + "/health", cfg, TEST_TIMEOUT);
            if (health.statusCode() / 100 != 2) {
                return "服务可达但健康检查返回 " + health.statusCode() + "，请确认地址是否为 WeKnora 后端（默认 8080 端口）";
            }
            HttpResponse<String> kbs = sendGet(base + "/api/v1/knowledge-bases", cfg, TEST_TIMEOUT);
            if (kbs.statusCode() == 401 || kbs.statusCode() == 403) {
                return "服务可达，但 API Key 无效或无权限（返回 " + kbs.statusCode() + "）";
            }
            if (kbs.statusCode() / 100 != 2) {
                return "服务可达，但取知识库列表失败：" + kbs.statusCode();
            }
            String body = kbs.body() == null ? "" : kbs.body();
            int count = countKnowledgeBases(body);
            return count >= 0 ? "连接正常，共 " + count + " 个知识库" : "连接正常";
        } catch (java.net.http.HttpTimeoutException e) {
            return "连接超时（" + TEST_TIMEOUT.toSeconds() + " 秒），请检查网络与地址";
        } catch (Exception e) {
            return "连接失败：" + rootMessage(e);
        }
    }

    // ==================== 提问 ====================

    @Override
    public BrandKbAskRespVO ask(BrandKbAskReqVO reqVO) {
        BrandKbConfigDO cfg = validateExists(reqVO.getConfigId());
        if (!Boolean.TRUE.equals(cfg.getEnabled())) {
            throw exception(KB_CONFIG_DISABLED);
        }
        // 内置引擎（pgvector）：本地检索 + 复用 AgentLlmClient 生成，不依赖外部服务
        if ("builtin".equalsIgnoreCase(cfg.getProvider())) {
            KbAnswerEngine engine = answerEngines.stream()
                    .filter(e -> e.supports("builtin")).findFirst()
                    .orElseThrow(() -> exception(KB_EMBEDDING_NOT_CONFIGURED));
            // 续会话的指代性追问（「那超过十米怎么处理？」）单独检索会归零 —— 拼上前几轮提问再查
            String retrievalQuery = buildRetrievalQuery(
                    reqVO.getSessionId(), SecurityFrameworkUtils.getLoginUserId(), reqVO.getQuery());
            BrandKbAskRespVO resp = engine.ask(cfg, retrievalQuery);
            /*
             * 对话日志：只在 builtin 分支落库。
             * WeKnora 是外部转发 —— 回答内容与引用由品牌方的引擎给出，
             * 我们不掌控格式，也没法保证「记录的答案」和用户看到的一致，落下来只会误导事后排查。
             *
             * 失败只 warn：历史记录是附加能力，不能因为写库失败把已经拿到的答案丢掉。
             */
            try {
                appendChatLog(reqVO, resp);
            } catch (Exception e) {
                log.warn("[ask][对话日志落库失败，不影响回答 configId={}]", reqVO.getConfigId(), e);
            }
            return resp;
        }
        // 以下保持原 WeKnora 转发逻辑不动
        long start = System.currentTimeMillis();
        String base = normalizeBase(cfg.getBaseUrl());

        try {
            // 1) 建会话（WeKnora 的问答端点必须带 sessionId）
            String sessionId = createSession(base, cfg);
            if (StrUtil.isBlank(sessionId)) {
                throw exception(KB_UPSTREAM_ERROR, "创建会话失败");
            }

            // 2) 发问，读完整 SSE 流
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("query", reqVO.getQuery());
            List<String> kbIds = parseKbIds(cfg.getKnowledgeBaseIds());
            if (!kbIds.isEmpty()) {
                payload.put("knowledge_base_ids", kbIds);
            }
            String sse = postSse(base + "/api/v1/knowledge-chat/" + sessionId, cfg, payload);

            BrandKbAskRespVO resp = parseSseAnswer(sse);
            resp.setCostMs(System.currentTimeMillis() - start);
            if (StrUtil.isBlank(resp.getAnswer())) {
                resp.setAnswer("知识库里没有找到相关内容。可以换个说法，或在配置里确认知识库已解析完成。");
            }
            return resp;
        } catch (cn.iocoder.yudao.framework.common.exception.ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[ask] 调 WeKnora 失败 configId={} err={}", cfg.getId(), rootMessage(e));
            throw exception(KB_UPSTREAM_ERROR, rootMessage(e));
        }
    }

    // ==================== 对话日志 ====================

    /**
     * 把前几轮的 user 提问拼成检索前缀
     *
     * <p>为什么必须：续会话里的指代性追问单独拿去 embedding 会召回 0。
     * 实测 Q1「灯带每几米要补一次电？」refs=5；Q2「那超过十米怎么处理？」refs=0 ——
     * 文档里写的是「超过 10 米必须从两端同时供电」，中文数字对不上阿拉伯数字，字符层面就匹配不上。
     * 拼上前文后，检索串里带上了「灯带」「补电」这些锚点，才能命中同一块。
     *
     * <p>只拼 user 不拼 assistant：回答可能已经偏离原意，拼进去反而干扰召回。
     * <p>拼好的串<b>只用于检索</b>，落库的 content 仍然是用户原话（见 {@link #appendChatLog}）。
     */
    private String buildRetrievalQuery(Long sessionId, Long userId, String query) {
        if (sessionId == null || userId == null) {
            return query;
        }
        try {
            List<AgentChatMessageDO> recent = agentChatMessageMapper.selectRecentUserMessages(
                    TenantContextHolder.getRequiredTenantId(), sessionId, userId, RETRIEVAL_HISTORY_SIZE);
            if (recent == null || recent.isEmpty()) {
                return query;
            }
            // Mapper 按时间倒序取，反转成由旧到新，语义才和真实对话顺序一致
            List<AgentChatMessageDO> ordered = new ArrayList<>(recent);
            Collections.reverse(ordered);
            String prefix = ordered.stream()
                    .map(AgentChatMessageDO::getContent)
                    .filter(StrUtil::isNotBlank)
                    .map(c -> StrUtil.maxLength(c.replaceAll("\\s+", " ").trim(), RETRIEVAL_HISTORY_ITEM_MAX))
                    .collect(Collectors.joining(" "));
            return StrUtil.isBlank(prefix) ? query : prefix + " " + query;
        } catch (Exception e) {
            // 表不存在、租户上下文缺失都退回单轮检索：拼前缀是加分项，不能把整个问答拖挂
            log.warn("[buildRetrievalQuery][回捞历史失败，按单轮检索]", e);
            return query;
        }
    }

    /**
     * 把「本次提问 + 回答」写进对话日志（source = 知识问答）
     *
     * 只处理内置引擎的成功路径，调用方已经 try-catch —— 这里不再兜异常，
     * 否则「哪一步失败」会被压成一句话，排查时没有栈。
     */
    private void appendChatLog(BrandKbAskReqVO reqVO, BrandKbAskRespVO resp) {
        Long uid = SecurityFrameworkUtils.getLoginUserId();
        Long sid = agentChatLogService.appendUserMessage(reqVO.getSessionId(),
                AgentChatLogService.SOURCE_KB, reqVO.getQuery(), uid);
        Integer cost = resp.getCostMs() == null
                ? null : (int) Math.min(Integer.MAX_VALUE, resp.getCostMs());
        // kb 没有工具调用链，只有引用：toolSteps 传 null，refs 用检索结果
        agentChatLogService.appendAssistantMessage(sid, AgentChatLogService.SOURCE_KB,
                resp.getAnswer(), null, toRefMaps(resp.getReferences()), cost, uid);
        // 回传会话编号：前端下次提问带上它，历史里才能续成一段完整对话
        resp.setSessionId(sid);
    }

    /**
     * 引用转成落库用的结构
     *
     * 标题链同时写 headingPath 与 knowledgeTitle：前端的 ChatRefVO 两个字段都声明了，
     * 历史页将来不管渲染哪个都能取到值，省得再回头补一次数据迁移。
     */
    private static List<Map<String, Object>> toRefMaps(List<BrandKbAskRespVO.Reference> references) {
        if (references == null || references.isEmpty()) {
            return null;
        }
        List<Map<String, Object>> list = new ArrayList<>(references.size());
        for (BrandKbAskRespVO.Reference reference : references) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("title", reference.getTitle());
            one.put("content", reference.getContent());
            one.put("score", reference.getScore());
            one.put("headingPath", reference.getKnowledgeTitle());
            one.put("knowledgeTitle", reference.getKnowledgeTitle());
            list.add(one);
        }
        return list;
    }

    // ==================== HTTP ====================

    private String createSession(String base, BrandKbConfigDO cfg) throws Exception {
        Map<String, Object> body = Map.of("title", "后台问答");
        HttpResponse<String> r = sendJson(base + "/api/v1/sessions", cfg, body, TEST_TIMEOUT);
        if (r.statusCode() / 100 != 2) {
            return null;
        }
        // 兼容 {data:{id}} 与 {id} 两种包裹
        var node = readTree(r.body());
        if (node == null) return null;
        var data = node.get("data");
        if (data != null && data.get("id") != null) return data.get("id").asText();
        if (node.get("id") != null) return node.get("id").asText();
        return null;
    }

    private String postSse(String url, BrandKbConfigDO cfg, Map<String, Object> body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(ASK_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream");
        applyAuth(b, cfg);
        b.POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJsonString(body)));
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() / 100 != 2) {
            throw exception(KB_UPSTREAM_ERROR, "问答接口返回 " + r.statusCode());
        }
        return r.body();
    }

    private HttpResponse<String> sendGet(String url, BrandKbConfigDO cfg, Duration timeout) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(timeout).GET();
        applyAuth(b, cfg);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sendJson(String url, BrandKbConfigDO cfg,
                                          Map<String, Object> body, Duration timeout) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("Content-Type", "application/json");
        applyAuth(b, cfg);
        b.POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJsonString(body)));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * WeKnora 服务端集成用 API Key（X-API-Key），不是 Bearer。
     * 空间隔离靠 X-Tenant-ID —— 多品牌共用一套 WeKnora 时靠它区分。
     */
    private void applyAuth(HttpRequest.Builder b, BrandKbConfigDO cfg) {
        if (StrUtil.isNotBlank(cfg.getApiKey())) {
            b.header("X-API-Key", cfg.getApiKey());
        }
        if (StrUtil.isNotBlank(cfg.getWeknoraTenantId())) {
            b.header("X-Tenant-ID", cfg.getWeknoraTenantId());
        }
    }

    // ==================== SSE 解析 ====================

    /**
     * 把 SSE 流拆成「逐段回答」。WeKnora 的流里可能是 delta 片段，也可能是完整 answer，
     * 所以两种都认：遇到 answer/content/delta 字段就累加，重复的整段答案直接覆盖。
     * 引用在 references / knowledge 字段里。
     */
    private BrandKbAskRespVO parseSseAnswer(String sse) {
        BrandKbAskRespVO resp = new BrandKbAskRespVO();
        StringBuilder answer = new StringBuilder();
        List<BrandKbAskRespVO.Reference> refs = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        if (StrUtil.isBlank(sse)) return resp;

        for (String rawLine : sse.split("\n")) {
            String line = rawLine.trim();
            if (!line.startsWith("data:")) continue;
            String json = line.substring(5).trim();
            if (json.isEmpty() || "[DONE]".equals(json)) continue;

            tools.jackson.databind.JsonNode node = readTree(json);
            if (node == null) continue;
            collectFrom(node, answer, refs, seen);
        }

        resp.setAnswer(answer.toString().trim());
        resp.setReferences(refs);
        return resp;
    }

    private void collectFrom(tools.jackson.databind.JsonNode jn, StringBuilder answer,
                             List<BrandKbAskRespVO.Reference> refs, Set<String> seen) {
        if (jn == null) {
            return;
        }
        if (jn.isArray()) {
            jn.forEach(child -> collectFrom(child, answer, refs, seen));
            return;
        }
        if (!jn.isObject()) return;

        for (String key : new String[]{"answer", "content", "delta", "text"}) {
            var v = jn.get(key);
            if (v != null && v.isTextual() && StrUtil.isNotBlank(v.asText())) {
                String t = v.asText();
                if (!answer.toString().contains(t)) {
                    answer.append(t);
                }
            }
        }

        var refArr = jn.get("references");
        if (refArr == null || !refArr.isArray()) refArr = jn.get("knowledge");
        if (refArr != null && refArr.isArray()) {
            refArr.forEach(item -> {
                var ref = new BrandKbAskRespVO.Reference();
                ref.setTitle(textOf(item, "title", "knowledge_title", "file_name"));
                ref.setContent(textOf(item, "content", "text", "chunk"));
                ref.setKnowledgeTitle(textOf(item, "knowledge_title", "title"));
                var score = item.get("score");
                if (score != null && score.isNumber()) ref.setScore(score.asDouble());
                String dedupe = ref.getTitle() + "|" + StrUtil.subPre(StrUtil.nullToEmpty(ref.getContent()), 60);
                if (seen.add(dedupe)) refs.add(ref);
            });
        }

        // 部分实现把结果再包一层
        for (String wrapper : new String[]{"data", "result", "payload"}) {
            var w = jn.get(wrapper);
            if (w != null) collectFrom(w, answer, refs, seen);
        }
    }

    private static String textOf(tools.jackson.databind.JsonNode jn, String... keys) {
        if (jn == null) return null;
        for (String k : keys) {
            var v = jn.get(k);
            if (v != null && v.isTextual()) return v.asText();
        }
        return null;
    }

    private static int countKnowledgeBases(String body) {
        try {
            var node = readTree(body);
            if (node == null) return -1;
            var arr = node.isArray() ? node : node.get("data");
            if (arr == null) return -1;
            if (arr.isArray()) return arr.size();
            var list = arr.get("list");
            return list != null && list.isArray() ? list.size() : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    // ==================== 工具 ====================

    private static String normalizeBase(String url) {
        String u = StrUtil.nullToEmpty(url).trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    private static List<String> parseKbIds(String json) {
        if (StrUtil.isBlank(json)) return List.of();
        try {
            List<String> out = new ArrayList<>();
            tools.jackson.databind.JsonNode n = tools.jackson.databind.json.JsonMapper.builder()
                    .build().readTree(json);
            if (n != null && n.isArray()) n.forEach(x -> out.add(x.asText()));
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    /** Jackson 3 没有 JsonUtils.parseObject(String)，统一走 readTree，解析失败返回 null */
    private static tools.jackson.databind.JsonNode readTree(String json) {
        if (StrUtil.isBlank(json)) return null;
        try {
            tools.jackson.databind.JsonNode n = tools.jackson.databind.json.JsonMapper.builder()
                    .build().readTree(json);
            return n == null || n.isMissingNode() ? null : n;
        } catch (Exception e) {
            return null;
        }
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return StrUtil.blankToDefault(t.getMessage(), t.getClass().getSimpleName());
    }

    private void validateNameUnique(Long brandId, String name, Long excludeId) {
        BrandKbConfigDO exists = brandKbConfigMapper.selectByName(brandId, name);
        if (exists != null && !Objects.equals(exists.getId(), excludeId)) {
            throw exception(KB_CONFIG_NAME_DUPLICATE, name);
        }
    }

    private BrandKbConfigDO validateExists(Long id) {
        BrandKbConfigDO cfg = id == null ? null : brandKbConfigMapper.selectById(id);
        if (cfg == null) {
            throw exception(KB_CONFIG_NOT_EXISTS);
        }
        return cfg;
    }

    private void copyToEntity(BrandKbConfigSaveReqVO reqVO, BrandKbConfigDO entity, boolean isCreate) {
        // 「不传 = 不改」：配置页表单只提交 name/baseUrl/apiKey 等，从没提交过 brandId
        // （views/saas/kb/config/index.vue 全文没有 brandId）。之前无条件覆盖会把
        // 品牌专有配置清成 brand_id = NULL，而 brand_id 为空的语义是「公共库」，
        // 于是品牌 A 的资料对品牌 B 可见 —— 一次普通改名就完成越权，且无提示。
        // 新建时仍允许为空（公共库是合法状态）；编辑时只有显式传值才改。
        if (isCreate || reqVO.getBrandId() != null) {
            entity.setBrandId(reqVO.getBrandId());
        }
        // 接入方式：builtin=内置 pgvector 引擎，weknora=外部服务（默认，兼容存量数据）
        // 「不传=不改」与 brandId 同款处理：编辑时前端若没带这个字段，不能把已选的 builtin 打回 weknora。
        // 新建时必须兜底成 weknora：表虽然有 DEFAULT 'weknora'，但 MP 的 insert 会把显式 null 写进 SQL，
        // 覆盖掉库默认值，结果是 provider 为 null —— 分发处按「非 builtin 即 weknora」还能跑，
        // 但列表页的接入方式标签会显示成空。
        if (isCreate) {
            entity.setProvider(StrUtil.isNotBlank(reqVO.getProvider()) ? reqVO.getProvider() : "weknora");
        } else if (reqVO.getProvider() != null) {
            entity.setProvider(reqVO.getProvider());
        }
        entity.setName(reqVO.getName());
        // 地址同样是「不传=不改」：编辑时若请求里没有 baseUrl，不能把已有地址清成空串。
        // 传空串则按「确实要清空」处理 —— 内置模式（builtin）就是这么提交的。
        // 不这么做的话会与 updateConfig 里的按 provider 校验打架：校验用「库里已有的地址」
        // 判定通过，落库却写成了 ""，保存完这条 weknora 配置就永久连不上了。
        if (isCreate || reqVO.getBaseUrl() != null) {
            entity.setBaseUrl(normalizeBase(reqVO.getBaseUrl()));
        }
        entity.setWeknoraTenantId(reqVO.getWeknoraTenantId());
        if (reqVO.getKnowledgeBaseIds() != null) {
            entity.setKnowledgeBaseIds(JsonUtils.toJsonString(reqVO.getKnowledgeBaseIds()));
        }
        entity.setEnabled(reqVO.getEnabled() == null ? Boolean.TRUE : reqVO.getEnabled());
        entity.setRemark(reqVO.getRemark());
        // 修改时 apiKey 为空表示「不改」，避免前端拿不到掩码值就把它清空
        if (StrUtil.isNotBlank(reqVO.getApiKey())) {
            entity.setApiKey(reqVO.getApiKey());
        } else if (isCreate) {
            entity.setApiKey("");
        }
    }

    private static BrandKbConfigRespVO toRespVO(BrandKbConfigDO d) {
        BrandKbConfigRespVO v = new BrandKbConfigRespVO();
        v.setId(d.getId());
        v.setBrandId(d.getBrandId());
        // 存量数据 provider 可能为 null（列是后来加的，已给 DEFAULT 'weknora' 兜底），
        // 这里再兜一次：前端拿 null 会把下拉框显示成空、标签算不出文案
        v.setProvider(StrUtil.blankToDefault(d.getProvider(), "weknora"));
        v.setName(d.getName());
        v.setBaseUrl(d.getBaseUrl());
        v.setWeknoraTenantId(d.getWeknoraTenantId());
        v.setKnowledgeBaseIds(BrandKbServiceImpl.wrapIds(d.getKnowledgeBaseIds()));
        v.setEnabled(d.getEnabled());
        v.setRemark(d.getRemark());
        v.setCreateTime(d.getCreateTime());
        boolean has = StrUtil.isNotBlank(d.getApiKey());
        v.setHasApiKey(has);
        v.setApiKeyMasked(has ? mask(d.getApiKey()) : "");
        return v;
    }

    /** 掩码只露前 4 后 4，长度不够就全星号 */
    private static String mask(String key) {
        if (key.length() <= 8) return "********";
        return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
    }

    private static List<String> wrapIds(String json) {
        return parseKbIds(json);
    }
}
