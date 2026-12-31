/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentLlmConfigDO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容协议客户端 —— 只负责「怎么和模型说话」，不含任何业务判断
 *
 * <b>三个必须处理的服务端差异（都是实测踩出来的）</b>
 *   ① 思考模型（Qwen3 / DeepSeek-R1 一类）默认把内容全写进 {@code message.reasoning}，
 *      {@code message.content} 直接是 null。只读 content 的代码会拿到空字符串，
 *      表现成「模型没有返回内容」——看着像配置错了，其实是模型还在想。
 *   ② 同一批思考模型支持 {@code chat_template_kwargs.enable_thinking=false} 关掉思考，
 *      但**不是所有推理后端都认这个参数**（Ollama 老版本会直接 400）。
 *      所以不能无条件加，要「先用默认参数问一次，发现只有思考没答案，再带参数重试一次」。
 *   ③ 本地部署通常不校验 Key，硬发 {@code Bearer null} 反而会被某些网关判 401。
 *
 * <b>为什么不把重试逻辑放在调用方</b>
 *   「思考没答案」这件事和业务无关，是协议层的坑。放在这里，
 *   Wiki 助手、Agent 对话、工具循环调模型都自动获益，不用各自记得处理。
 */
@Slf4j
@Component
public class AgentLlmClient {

    /** 连接 10s / 读取 60s：模型首字可能慢，但不能无限等 */
    private static final int CONNECT_TIMEOUT_MS = (int) Duration.ofSeconds(10).toMillis();
    private static final int READ_TIMEOUT_MS = (int) Duration.ofSeconds(60).toMillis();

    /** 连通性探测：2s 就够，探测不能拖慢状态接口 */
    private static final int PROBE_CONNECT_TIMEOUT_MS = 2000;
    private static final int PROBE_READ_TIMEOUT_MS = 2000;

    /** 探测结果缓存时长：避免前端每次刷新都打模型 */
    private static final long PROBE_CACHE_MS = 60_000L;

    private final RestClient chatClient = RestClient.builder()
            .requestFactory(new SimpleClientHttpRequestFactory() {{
                setConnectTimeout(CONNECT_TIMEOUT_MS);
                setReadTimeout(READ_TIMEOUT_MS);
            }})
            .build();

    private final RestClient probeClient = RestClient.builder()
            .requestFactory(new SimpleClientHttpRequestFactory() {{
                setConnectTimeout(PROBE_CONNECT_TIMEOUT_MS);
                setReadTimeout(PROBE_READ_TIMEOUT_MS);
            }})
            .build();

    private volatile ProbeCache probeCache;

    /** 探测缓存：key 变了（改地址/改 Key）立即失效，不等到过期 */
    private record ProbeCache(String cacheKey, boolean reachable, String detail, long expireAt) {
    }

    /**
     * 发一次对话请求，返回模型原始响应
     *
     * <b>为什么自己序列化成 String 再发，而不是直接把 Map 交给 RestClient</b>
     *   实测踩过：用 {@code .body(Map)} 时 Spring 走的是流式写入，
     *   部分推理后端（mlx_lm.server 这类基于 uvicorn 的）会因为没有 Content-Length
     *   直接返回 {@code 411 Length Required}。序列化成 String 后长度确定，
     *   Content-Length 由框架自动带上，就不会再走 chunked。
     *
     * @param payload 已组装好的 OpenAI 请求体（model/messages/...）
     * @return 原始 JSON 文本；网络或协议异常直接抛，由调用方决定怎么展示
     */
    public String postChat(AgentLlmConfigDO config, Map<String, Object> payload) {
        String json = JsonUtils.toJsonString(payload);
        return chatClient.post()
                .uri(endpoint(config, "/chat/completions"))
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> {
                    if (notBlank(config.getApiKey())) {
                        headers.set("Authorization", "Bearer " + config.getApiKey());
                    }
                })
                .body(json)
                .retrieve()
                .body(String.class);
    }

    /**
     * 取回答文本。
     *
     * <b>为什么要剥 {@code <think>...</think>}</b>
     *   MiniMax M3 / DeepSeek-R1 这类模型，即使请求里已经 {@code thinking.type=disabled}，
     *   在**带工具结果的多轮**里仍会把一段思考过程直接写进 content，形如
     *   {@code <think>Let me look at the data...</think>答案}。不剥的话用户界面上会冒出
     *   一大段英文自言自语 —— 实测就出现过「用户问客户列表，回答开头是 There are 21 total customers...」。
     *
     * <b>为什么不把 reasoning 当答案</b>
     *   reasoning 是模型的草稿，直接展示比报错更糟。所以只有思考、没有正文时返回 null，
     *   让调用方走「关思考重试」。
     */
    @SuppressWarnings("unchecked")
    public String extractContent(String raw) {
        Map<String, Object> message = firstMessage(raw);
        if (message == null) {
            return null;
        }
        Object content = message.get("content");
        if (content == null) {
            return null;
        }
        String text = stripThinking(String.valueOf(content));
        return text.isBlank() ? null : text;
    }

    /**
     * 剥掉嵌在正文里的思考块
     *
     * 三种情况都要处理：
     *   ① 正常闭合：{@code <think>…</think>答案} → 留「答案」
     *   ② 被截断没闭合：{@code <think>…（截断）} → 不留内容（说明答案还没开始写）
     *   ③ 没有思考块：原样返回
     */
    static String stripThinking(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String text = raw;
        // 闭合的思考块可能存在多段，全部去掉
        text = text.replaceAll("(?is)<think(?:ing)?>.*?</think(?:ing)?>", "");
        // 剩下还有开标签没闭合 = 思考被 max_tokens 截断，正文还没开始
        if (text.matches("(?is).*<think(?:ing)?>.*")) {
            return "";
        }
        return text.trim();
    }

    /**
     * 发对话请求，并处理「思考模型只思考不回答」
     *
     * 流程：先按原样问一次 → 有 content 就直接返回 →
     * 只有 reasoning 没有 content 说明思考没跑完（max_tokens 被思考吃光了）→
     * 依次换「关闭思考」的参数再问，哪个后端认就用哪个。
     *
     * 全部失败时返回**第一次的原始响应**，让调用方看到最原始的错误，而不是最后一次的 400。
     */
    public String chatWithThinkingFallback(AgentLlmConfigDO config, Map<String, Object> payload) {
        String raw = postChat(config, payload);
        if (extractContent(raw) != null || !thinkingOnly(raw)) {
            return raw;
        }
        for (Map<String, Object> variant : noThinkingVariants(config.getProvider())) {
            Map<String, Object> retry = new LinkedHashMap<>(payload);
            retry.putAll(variant);
            try {
                String second = postChat(config, retry);
                if (extractContent(second) != null) {
                    log.info("[chatWithThinkingFallback][config({}) 思考关闭生效: {}]",
                            config.getName(), variant.keySet());
                    return second;
                }
            } catch (Exception e) {
                // 该后端不认这个参数（典型是 400 unknown field），换下一种写法
                log.info("[chatWithThinkingFallback][config({}) 参数 {} 不被接受: {}]",
                        config.getName(), variant.keySet(), brief(e.getMessage()));
            }
        }
        return raw;
    }

    /** 该响应是不是「只有思考过程、没有最终答案」 */
    @SuppressWarnings("unchecked")
    public boolean thinkingOnly(String raw) {
        Map<String, Object> message = firstMessage(raw);
        if (message == null) {
            return false;
        }
        Object content = message.get("content");
        boolean noContent = content == null || String.valueOf(content).isBlank();
        Object reasoning = message.get("reasoning");
        boolean hasReasoning = reasoning != null && !String.valueOf(reasoning).isBlank();
        return noContent && hasReasoning;
    }

    /** 响应里的工具调用列表；没有则空列表。不在这里执行，只负责解析 */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> extractToolCalls(String raw) {
        Map<String, Object> message = firstMessage(raw);
        if (message == null) {
            return List.of();
        }
        Object calls = message.get("tool_calls");
        if (!(calls instanceof List<?> list) || list.isEmpty()) {
            return List.of();
        }
        return (List<Map<String, Object>>) list;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> firstMessage(String raw) {
        if (!notBlank(raw)) {
            return null;
        }
        try {
            Map<String, Object> root = JsonUtils.parseObject(raw, Map.class);
            Object choices = root == null ? null : root.get("choices");
            if (!(choices instanceof List<?> list) || list.isEmpty()) {
                return null;
            }
            Object first = list.get(0);
            if (!(first instanceof Map<?, ?> choice)) {
                return null;
            }
            Object msg = choice.get("message");
            return msg instanceof Map<?, ?> ? (Map<String, Object>) msg : null;
        } catch (Exception e) {
            log.warn("[firstMessage] 响应解析失败: {}", brief(raw));
            return null;
        }
    }

    // ==================== 连通性探测 ====================

    /**
     * 模型服务是否真的连得上
     *
     * <b>为什么要真探测</b>
     *   只看「配置字段填没填」会给出假的 available=true。
     *   实测踩过：默认模型指向本机 11434，Ollama 根本没启动，
     *   状态接口照旧说可用，用户提第一个问题才看到 Connection refused。
     *
     * <b>为什么用 /models 而不是发一次对话</b>
     *   对话要花 token、要等首字，状态接口每秒都可能被调；/models 是标准 OpenAI 端点，
     *   几乎零成本。个别网关不实现该端点会返回 404 —— 那种情况按「可达」处理，
     *   因为 404 说明主机和端口是通的，只是没这个路由，真正的能力要靠聊天验证。
     */
    public boolean reachable(AgentLlmConfigDO config) {
        if (config == null || !notBlank(config.getBaseUrl())) {
            return false;
        }
        String cacheKey = config.getBaseUrl() + "|" + config.getModel() + "|" + nullToEmpty(config.getApiKey());
        ProbeCache cached = probeCache;
        long now = System.currentTimeMillis();
        if (cached != null && cached.cacheKey().equals(cacheKey) && cached.expireAt() > now) {
            return cached.reachable();
        }
        boolean ok;
        String detail;
        try {
            probeClient.get()
                    .uri(endpoint(config, "/models"))
                    .headers(headers -> {
                        if (notBlank(config.getApiKey())) {
                            headers.set("Authorization", "Bearer " + config.getApiKey());
                        }
                    })
                    .retrieve()
                    .toBodilessEntity();
            ok = true;
            detail = null;
        } catch (Exception e) {
            // 404/405 说明主机端口可达，只是没实现 /models —— 不当作不可用
            String msg = String.valueOf(e.getMessage());
            ok = msg.contains("404") || msg.contains("405");
            detail = ok ? null : brief(msg);
        }
        probeCache = new ProbeCache(cacheKey, ok, detail, now + PROBE_CACHE_MS);
        return ok;
    }

    /** 最近一次探测的失败原因（成功则为 null），给前端提示用 */
    public String lastProbeError() {
        ProbeCache cached = probeCache;
        return cached == null ? null : cached.detail();
    }

    /** 手动失效缓存：用户点「测试连接」或改了配置后调用 */
    public void invalidateProbe() {
        probeCache = null;
    }

    private static String endpoint(AgentLlmConfigDO config, String suffix) {
        String base = config.getBaseUrl();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + suffix;
    }

    /**
     * 「关闭思考」的请求参数 —— 各家写法不一样，不能一套通用
     *
     * 实测：
     *   - 通义 / Qwen 系（含本地 mlx、vLLM 起 Qwen3）认 {@code chat_template_kwargs.enable_thinking=false}
     *   - MiniMax 认自己的 {@code thinking:{type:"disabled"}}
     *   - 给不认识该参数的后端硬塞会直接 400
     *
     * 所以返回**按优先级排好的候选**，调用方依次试，第一个不报错且拿到 content 的就用。
     * 这样不管对接哪家，第一次提问都不会因为「猜错参数名」而失败。
     */
    public static List<Map<String, Object>> noThinkingVariants(String provider) {
        Map<String, Object> qwenStyle = new LinkedHashMap<>();
        Map<String, Object> kwargs = new LinkedHashMap<>();
        kwargs.put("enable_thinking", false);
        qwenStyle.put("chat_template_kwargs", kwargs);

        Map<String, Object> minimaxStyle = new LinkedHashMap<>();
        Map<String, Object> thinking = new LinkedHashMap<>();
        thinking.put("type", "disabled");
        minimaxStyle.put("thinking", thinking);

        // MiniMax 优先用自己的；其余默认按 Qwen 系写法
        if ("minimax".equalsIgnoreCase(provider)) {
            return List.of(minimaxStyle, qwenStyle);
        }
        return List.of(qwenStyle, minimaxStyle);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    public static String brief(String s) {
        if (s == null) {
            return "无";
        }
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
