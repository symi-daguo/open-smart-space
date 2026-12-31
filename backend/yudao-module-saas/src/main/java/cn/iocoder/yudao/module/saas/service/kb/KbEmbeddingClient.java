/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.kb;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.dal.dataobject.kb.KbEmbeddingConfigDO;
import cn.iocoder.yudao.module.saas.dal.mysql.kb.KbEmbeddingConfigMapper;
import cn.iocoder.yudao.module.saas.framework.kb.config.KbProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * Embedding 客户端（OpenAI 兼容 /embeddings，另含 MiniMax 私有协议）
 *
 * <h3>为什么同一个客户端里塞两套协议</h3>
 * MiniMax 的 /v1/embeddings 不是 OpenAI 兼容的：入参是 {@code texts}（不是 input）、
 * 必须带非对称的 {@code type=db|query}、不支持 dimensions；响应是顶层 {@code vectors}
 * （不是 data[].embedding，也没有 index）。差异全在字段名和一层状态码上，
 * 为它单独开一个 Client 会让「选哪套配置、走哪条路」散在两个类里，
 * 所以这里只按 {@code provider} 分两个分支，重试/超时/切批完全共用。
 *
 * <h3>为什么照 AgentLlmClient 的写法，而不是 java.net.http.HttpClient</h3>
 * 同一个模块里两种客户端都有先例（{@code AgentLlmClient} 用 RestClient，
 * {@code BrandKbServiceImpl} 用 HttpClient），这里选 RestClient：
 * <ol>
 *   <li>本次要发的是「一次请求 → 一个 JSON 响应」，没有 SSE / 流式 / 手工拼 header 的需求，
 *       正是 RestClient 的甜点；HttpClient 在这里只会多出 URI/Builder/send 三层样板；</li>
 *   <li>同目录旁边就是 {@code AgentLlmClient}，两个「调大模型基础设施」的客户端保持同一套写法，
 *       以后改超时、加代理、加重试只改一处心智模型；</li>
 *   <li>HttpClient 那套在 {@code BrandKbServiceImpl} 里是因为要吃 SseEventSource 原始流，
 *       这里没有那个约束，不必为了「一致」而选更啰嗦的。</li>
 * </ol>
 *
 * <h3>为什么自己序列化成 String 再发（不是 .body(Map)）</h3>
 * 与 {@code AgentLlmClient.postChat} 同一个坑：传 Map 时 Spring 走流式写入，
 * 没有 Content-Length，部分 uvicorn 基座的后端直接返 {@code 411 Length Required}。
 * 先 {@code JsonUtils.toJsonString} 再 {@code .body(json)}，长度确定，不会走 chunked。
 *
 * <h3>为什么解析完必须校验「长度 + 非全零」</h3>
 * 这是本模块最容易「建库成功但检索全是 0 分」的一处：
 *   {@code encoding_format} 在部分老版本服务端默认是 {@code base64}，
 *   返回的是 base64 串而不是数字数组，宽松解析会得到一堆 0 —— 写进 pgvector 也是合法向量，
 *   建库全绿，检索却永远 0 相似度，而且**没有任何报错**。
 *   所以：① 请求里显式要 {@code float}；② 拿到的向量必须长度 == 列定义 1536 且不全零，
 *   否则当场抛错，让 kb_document 落到 status=4 并在列表上显示原因。
 */
@Slf4j
@Component
public class KbEmbeddingClient {

    /**
     * 单次请求最多几条文本。
     *
     * DashScope（通义）text-embedding-v4 的硬上限是 10；调大不是变快，而是整批 400。
     * 库里 kb_embedding_config.batch_size 可以比这个小（省 token 预算），但不会比它大 ——
     * 上限写死在这里，配置只做「往下调」。
     */
    private static final int MAX_BATCH = 10;

    /**
     * kb_chunk.embedding 是 vector(1536)，这是库层面的硬事实。
     * 配置里 dimensions 填错时不要等到 insert 才让 PG 报一句看不懂的
     * "expected 1536 dimensions, not 1024"，在这里提前拦。
     *
     * <p>为什么是 1536 而不是 1024：MiniMax embo-01 的维度是**固定 1536 且不可配**，
     * 通义 text-embedding-v4 支持 dimensions=1536，两者可以共用同一列；
     * bge-m3 的 1024 因此不兼容，换它必须重建列 + 重算全部向量。
     */
    public static final int COLUMN_DIMENSIONS = 1536;

    /** 连接超时固定 5s：建连慢是网络问题，等 30s 也不会变好 */
    private static final int CONNECT_TIMEOUT_MS = (int) Duration.ofSeconds(5).toMillis();

    @Resource
    private KbEmbeddingConfigMapper kbEmbeddingConfigMapper;

    @Resource
    private KbProperties kbProperties;

    private RestClient restClient;

    @PostConstruct
    void init() {
        int readTimeoutMs = (int) Duration.ofSeconds(readTimeoutSeconds()).toMillis();
        this.restClient = RestClient.builder()
                .requestFactory(new SimpleClientHttpRequestFactory() {{
                    setConnectTimeout(CONNECT_TIMEOUT_MS);
                    setReadTimeout(readTimeoutMs);
                }})
                .build();
    }

    // ==================== 对外入口 ====================

    /**
     * 单条文本向量化
     *
     * @param tenantId  租户，决定用哪套 embedding 配置
     * @param text      待向量化文本，空文本直接返回 null（调用方自己决定要不要继续）
     * @param querySide true = 提问侧（MiniMax 要 type=query），false = 建库侧（type=db）。
     *                  这里刻意不提供「默认 false」的重载：MiniMax 用错 type 不会报错，
     *                  只会静默掉召回，让调用方必须显式表态。
     */
    public float[] embed(Long tenantId, String text, boolean querySide) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        List<float[]> vectors = embedBatch(tenantId, List.of(text), querySide);
        return vectors.isEmpty() ? null : vectors.get(0);
    }

    /**
     * 批量向量化
     *
     * <p>内部按 10 条一批切分并对齐顺序，调用方可以一次把几百个分块丢进来 ——
     * 分批是协议约束，不该让每个调用方各写一遍。
     *
     * @param querySide true = 提问侧，false = 建库侧；同样不给默认值，理由见 {@link #embed}
     * @return 与入参一一对应的向量列表（顺序保证一致）
     */
    public List<float[]> embedBatch(Long tenantId, List<String> texts, boolean querySide) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        EmbeddingEndpoint endpoint = resolveEndpoint(tenantId);
        int batchSize = effectiveBatchSize(endpoint.batchSize());

        List<float[]> result = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += batchSize) {
            int to = Math.min(from + batchSize, texts.size());
            result.addAll(requestOnce(endpoint, texts.subList(from, to), querySide));
        }
        return result;
    }

    // ==================== 配置解析 ====================

    /**
     * 取本次调用要用的地址 / Key / 模型
     *
     * 优先级（与 KbProperties 的注释一致）：库里启用的那行 > yaml 里带 Key 的兜底。
     * 两次都拿不到就抛 KB_EMBEDDING_NOT_CONFIGURED —— 提示语是「请先去知识库设置里填」，
     * 比让请求带着空 Key 打过去、再拿一个 401 回来要好得多。
     */
    private EmbeddingEndpoint resolveEndpoint(Long tenantId) {
        KbProperties.Embedding fallback = kbProperties.getEmbedding();
        KbEmbeddingConfigDO row = kbEmbeddingConfigMapper.selectByTenantId(tenantId);

        if (row != null) {
            // 停用 = 明确不想用，不要偷偷回落到 yaml，否则用户在设置页关掉也关不掉
            if (!Integer.valueOf(1).equals(row.getEnabled())) {
                throw exception(KB_EMBEDDING_NOT_CONFIGURED);
            }
            if (StrUtil.isBlank(row.getBaseUrl()) || StrUtil.isBlank(row.getModel())) {
                throw exception(KB_EMBEDDING_NOT_CONFIGURED);
            }
            return new EmbeddingEndpoint(
                    // provider 为空时回落 yaml：老库该列可能没填，走错协议不会报错、只会静默掉召回
                    StrUtil.blankToDefault(row.getProvider(), fallback.getProvider()),
                    normalizeBase(row.getBaseUrl()),
                    row.getApiKey(),
                    row.getModel(),
                    row.getDimensions() == null ? fallback.getDimensions() : row.getDimensions(),
                    row.getBatchSize() == null ? fallback.getBatchSize() : row.getBatchSize());
        }

        // 无库内配置：只有 yaml 里真的填了 Key 才兜底。
        // 只填 baseUrl 不填 Key 的「半配」状态视同未配置 —— 打过去必然 401。
        if (StrUtil.isNotBlank(fallback.getBaseUrl()) && StrUtil.isNotBlank(fallback.getApiKey())) {
            return new EmbeddingEndpoint(
                    fallback.getProvider(),
                    normalizeBase(fallback.getBaseUrl()),
                    fallback.getApiKey(),
                    fallback.getModel(),
                    fallback.getDimensions(),
                    fallback.getBatchSize());
        }
        throw exception(KB_EMBEDDING_NOT_CONFIGURED);
    }

    private int effectiveBatchSize(Integer configured) {
        if (configured == null || configured <= 0) {
            return MAX_BATCH;
        }
        return Math.min(configured, MAX_BATCH);
    }

    private int readTimeoutSeconds() {
        Integer seconds = kbProperties.getEmbedding().getTimeoutSeconds();
        return seconds == null || seconds <= 0 ? 30 : seconds;
    }

    // ==================== 单批请求 ====================

    private List<float[]> requestOnce(EmbeddingEndpoint endpoint, List<String> inputs, boolean querySide) {
        boolean miniMax = isMiniMax(endpoint.provider());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", endpoint.model());
        if (miniMax) {
            // MiniMax 不是 OpenAI 协议：字段是 texts 不是 input，也不接受 dimensions。
            // type 必须带且必须区分 db/query（非对称 embedding），用错不报错只掉召回。
            payload.put("texts", inputs);
            payload.put("type", querySide ? "query" : "db");
        } else {
            payload.put("input", inputs);
            payload.put("dimensions", endpoint.dimensions());
            // 显式要 float：默认值在部分服务端是 base64，解出来全 0（见类注释）
            payload.put("encoding_format", "float");
        }

        String raw;
        try {
            raw = restClient.post()
                    .uri(endpoint.baseUrl() + "/embeddings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        // 本地部署通常不校验 Key，硬发 "Bearer null" 反而被网关判 401
                        if (StrUtil.isNotBlank(endpoint.apiKey())) {
                            headers.set("Authorization", "Bearer " + endpoint.apiKey());
                        }
                    })
                    .body(JsonUtils.toJsonString(payload))
                    .retrieve()
                    .body(String.class);
        } catch (Exception e) {
            log.warn("[requestOnce][embedding 请求失败 url({}) model({}) 条数({}) err({})]",
                    endpoint.baseUrl(), endpoint.model(), inputs.size(), brief(e));
            throw exception(KB_EMBEDDING_FAILED, brief(e));
        }
        return parseAndValidate(raw, endpoint, inputs.size());
    }

    /**
     * 是否走 MiniMax 协议（字段 texts / vectors / type，且没有 dimensions 参数）
     *
     * 拼写兼容 minimax / MiniMax / MINIMAX，避免库里的配置大小写不一致导致
     * 悄悄走回 OpenAI 分支、拿一个 400 才发现。
     */
    private static boolean isMiniMax(String provider) {
        return "minimax".equalsIgnoreCase(StrUtil.nullToEmpty(provider).trim());
    }

    /**
     * 解析 + 校验
     *
     * <p>OpenAI 兼容响应：{@code {"data":[{"embedding":[...],"index":0}, ...]}}
     * 按 index 排序而不是按数组顺序 —— 协议只说 index 才是对齐依据，
     * 顺序错了会让分块和向量串位（检索出来的正文和问题完全无关，极难排查）。
     *
     * <p>MiniMax 响应：{@code {"vectors":[[...],[...]],"base_resp":{"status_code":0}}}
     * 没有 index，顺序即入参顺序；且 HTTP 200 也可能是业务失败，必须先看 base_resp。
     */
    @SuppressWarnings("unchecked")
    private List<float[]> parseAndValidate(String raw, EmbeddingEndpoint endpoint, int expected) {
        Map<String, Object> root;
        try {
            root = JsonUtils.parseObject(raw, Map.class);
        } catch (Exception e) {
            log.warn("[parseAndValidate][响应不是 JSON: {}]", brief(raw));
            throw exception(KB_EMBEDDING_FAILED, "响应不是合法 JSON");
        }

        float[][] ordered;
        if (isMiniMax(endpoint.provider())) {
            ordered = parseMiniMax(raw, root, expected);
        } else {
            ordered = parseOpenAiCompatible(raw, root, expected);
        }

        List<float[]> result = new ArrayList<>(expected);
        for (int i = 0; i < expected; i++) {
            float[] vec = ordered[i];
            if (vec == null) {
                throw exception(KB_EMBEDDING_FAILED, "少返回了第 " + i + " 条的向量");
            }
            if (vec.length != COLUMN_DIMENSIONS) {
                // 配置写 1024（如 bge-m3）时这里就拦下来了，不用等 PG 插入时抛维度不符
                throw exception(KB_EMBEDDING_DIM_MISMATCH, COLUMN_DIMENSIONS, vec.length);
            }
            if (isAllZero(vec)) {
                throw exception(KB_EMBEDDING_FAILED,
                        "向量全为 0（多为 encoding_format 未生效，检查模型 " + endpoint.model() + " 是否支持 dimensions 参数）");
            }
            result.add(vec);
        }
        return result;
    }

    /** MiniMax：vectors 是二维数组，顺序即入参顺序，失败信息在 base_resp.status_code */
    private float[][] parseMiniMax(String raw, Map<String, Object> root, int expected) {
        // HTTP 200 也可能是业务失败（2013 = 参数错误），不先看 base_resp 会把空响应误判成「少返回向量」
        Map<?, ?> baseResp = root == null ? null : (Map<?, ?>) root.get("base_resp");
        Object statusCode = baseResp == null ? null : baseResp.get("status_code");
        if (statusCode != null && !"0".equals(String.valueOf(statusCode))) {
            throw exception(KB_EMBEDDING_FAILED,
                    "MiniMax 返回 " + statusCode + "：" + baseResp.get("status_msg"));
        }

        Object vecNode = root == null ? null : root.get("vectors");
        if (!(vecNode instanceof List<?> list) || list.isEmpty()) {
            throw exception(KB_EMBEDDING_FAILED, "响应里没有 vectors（" + brief(raw) + "）");
        }
        if (list.size() != expected) {
            throw exception(KB_EMBEDDING_FAILED, "返回 " + list.size() + " 条向量，期望 " + expected + " 条");
        }

        float[][] ordered = new float[expected][];
        for (int i = 0; i < expected; i++) {
            if (!(list.get(i) instanceof List<?> numbers)) {
                throw exception(KB_EMBEDDING_FAILED, "vectors[" + i + "] 不是数组");
            }
            float[] vec = new float[numbers.size()];
            for (int j = 0; j < numbers.size(); j++) {
                // Jackson 解析出来可能是 Double 也可能是 BigDecimal，统一走 Number 取值
                Object n = numbers.get(j);
                vec[j] = n instanceof Number num ? num.floatValue() : 0f;
            }
            ordered[i] = vec;
        }
        return ordered;
    }

    /** OpenAI 兼容：data[].embedding + 按 index 回填 */
    private float[][] parseOpenAiCompatible(String raw, Map<String, Object> root, int expected) {
        Object dataNode = root == null ? null : root.get("data");
        if (!(dataNode instanceof List<?> list) || list.isEmpty()) {
            throw exception(KB_EMBEDDING_FAILED, "响应里没有 data（" + brief(raw) + "）");
        }

        float[][] ordered = new float[expected][];
        int fallbackIndex = 0;
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            Object vecNode = map.get("embedding");
            if (!(vecNode instanceof List<?> numbers)) {
                // base64 模式会返回 String，这里直接判失败，不要猜
                throw exception(KB_EMBEDDING_FAILED, "embedding 字段不是数组（可能服务端返回了 base64）");
            }
            float[] vec = new float[numbers.size()];
            for (int i = 0; i < numbers.size(); i++) {
                Object n = numbers.get(i);
                vec[i] = n instanceof Number num ? num.floatValue() : 0f;
            }
            int index = map.get("index") instanceof Number num ? num.intValue() : fallbackIndex;
            if (index < 0 || index >= expected) {
                index = fallbackIndex;
            }
            ordered[index] = vec;
            fallbackIndex = Math.min(fallbackIndex + 1, expected - 1);
        }
        return ordered;
    }

    private static boolean isAllZero(float[] vec) {
        for (float v : vec) {
            if (v != 0f) {
                return false;
            }
        }
        return true;
    }

    private static String normalizeBase(String url) {
        String u = StrUtil.nullToEmpty(url).trim();
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    private static String brief(String s) {
        if (s == null) {
            return "无";
        }
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }

    private static String brief(Exception e) {
        String msg = e.getMessage();
        return brief(msg == null ? e.getClass().getSimpleName() : msg);
    }

    /**
     * 一次调用用到的可变参数，避免在方法之间反复穿 6 个参数
     *
     * <p>provider 决定走哪套请求/响应协议（MiniMax 用 texts/vectors/type，其余按 OpenAI 兼容）；
     * 它必须跟着 endpoint 一起解析出来，否则 yaml 兜底那条路径上没有 provider 可读。
     */
    private record EmbeddingEndpoint(String provider, String baseUrl, String apiKey, String model,
                                     Integer dimensions, Integer batchSize) {
    }
}
