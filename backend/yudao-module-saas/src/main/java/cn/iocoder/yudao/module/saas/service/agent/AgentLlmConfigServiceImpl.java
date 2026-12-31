/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentLlmConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentLlmConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentLlmProviderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentLlmConfigDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentLlmConfigMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.*;

/**
 * 大模型配置 Service 实现
 *
 * 三条不能省的处理：
 *   1. apiKey 只出不进掩码 —— 前端拿到的是 ****abcd，回存时若还是这个形态就保留原值，
 *      否则一次「什么都没改」的保存就把 Key 写坏，助手再也调不通。
 *   2. 默认模型唯一 —— 用「先全清再置一」而不是只置一，避免出现两条都标默认、
 *      助手取到哪条看运气。
 *   3. 工具白名单按内置目录校验 —— 乱填一个不存在的工具名会让助手以为「有这个能力」，
 *      到时候调用失败变成排查噩梦。
 */
@Slf4j
@Service
public class AgentLlmConfigServiceImpl implements AgentLlmConfigService {

    /** 厂商预设：国内外常见 + 本地自建。baseUrl 是官方文档给的 OpenAI 兼容地址 */
    private static final List<AgentLlmProviderRespVO> PROVIDERS = List.of(
            new AgentLlmProviderRespVO("deepseek", "深度求索 DeepSeek", "cloud", true, true,
                    "https://api.deepseek.com/v1",
                    List.of("deepseek-chat", "deepseek-reasoner"),
                    "国内直连、便宜，中文强；reasoner 是推理模型，响应慢但准"),
            new AgentLlmProviderRespVO("qwen", "阿里通义千问", "cloud", true, true,
                    "https://dashscope.aliyuncs.com/compatible-mode/v1",
                    List.of("qwen-plus", "qwen-max", "qwen-turbo", "qwen-long"),
                    "阿里云百炼控制台拿 Key；兼容模式与 OpenAI 接口一致"),
            new AgentLlmProviderRespVO("moonshot", "月之暗面 Kimi", "cloud", true, true,
                    "https://api.moonshot.cn/v1",
                    List.of("moonshot-v1-8k", "moonshot-v1-32k", "moonshot-v1-128k"),
                    "长上下文见长，128k 适合整份方案通读"),
            new AgentLlmProviderRespVO("zhipu", "智谱 GLM", "cloud", true, true,
                    "https://open.bigmodel.cn/api/paas/v4",
                    List.of("glm-4-plus", "glm-4-flash", "glm-4-air"),
                    "glm-4-flash 有免费额度，适合先试通"),
            new AgentLlmProviderRespVO("baichuan", "百川智能", "cloud", true, true,
                    "https://api.baichuan-ai.com/v1",
                    List.of("Baichuan4", "Baichuan3-Turbo"),
                    "国内合规模型，政企客户常用"),
            new AgentLlmProviderRespVO("openai", "OpenAI", "cloud", false, true,
                    "https://api.openai.com/v1",
                    List.of("gpt-4o", "gpt-4o-mini", "gpt-4.1"),
                    "国内需自备代理或中转地址；把 base_url 换成中转即可"),
            new AgentLlmProviderRespVO("ollama", "Ollama（本地）", "local", true, false,
                    "http://127.0.0.1:11434/v1",
                    List.of("qwen2.5:7b", "qwen2.5:14b", "llama3.1:8b", "deepseek-r1:7b", "gemma2:9b"),
                    "本机或内网机器跑 ollama serve；模型名用 ollama list 里的名字"),
            new AgentLlmProviderRespVO("vllm", "vLLM（本地）", "local", true, false,
                    "http://127.0.0.1:8000/v1",
                    List.of("Qwen2.5-7B-Instruct", "DeepSeek-R1-Distill-Qwen-7B"),
                    "显卡机器上用 vLLM 起服务，吞吐比 Ollama 高，适合多人共用"),
            new AgentLlmProviderRespVO("lmstudio", "LM Studio（本地）", "local", true, false,
                    "http://127.0.0.1:1234/v1",
                    List.of("qwen2.5-7b-instruct", "llama-3.1-8b-instruct"),
                    "Mac/Windows 桌面端，图形界面挑模型，适合单机试用"),
            new AgentLlmProviderRespVO("minimax", "MiniMax 稀宇", "cloud", true, true,
                    "https://api.minimaxi.com/v1",
                    List.of("MiniMax-M3", "MiniMax-M2"),
                    "国内账号用 api.minimaxi.com；海外账号要改成 api.minimax.io（区域不匹配会 401）。"
                            + "M3 是思考模型，默认只输出思考过程，系统会自动关掉思考取正式回答"),
            new AgentLlmProviderRespVO("mlx", "mlx-lm（Mac 本地）", "local", true, false,
                    "http://127.0.0.1:1235/v1",
                    List.of("Qwen3.5-4B-4bit"),
                    "macOS 本机（MLX 框架）跑 python -m mlx_lm.server --model <模型目录> --port 1235。"
                            + "模型名要填启动时那个完整目录路径，填短名它会去 HuggingFace 找并报 401"),
            new AgentLlmProviderRespVO("custom", "自定义 / 中转", "cloud", true, true,
                    "https://your-gateway.example.com/v1",
                    List.of(),
                    "任何 OpenAI 兼容网关：one-api、new-api、自建反代都填这里"));

    private static final Map<String, AgentLlmProviderRespVO> PROVIDER_MAP = PROVIDERS.stream()
            .collect(java.util.stream.Collectors.toMap(AgentLlmProviderRespVO::getProvider, p -> p));

    @Resource
    private AgentLlmConfigMapper agentLlmConfigMapper;
    @Resource
    private AgentKeyService agentKeyService;

    /** 连接 10s / 读取 30s：测试连接不该让用户等一分钟 */
    private final RestClient testClient = RestClient.builder()
            .requestFactory(new SimpleClientHttpRequestFactory() {{
                setConnectTimeout((int) Duration.ofSeconds(10).toMillis());
                setReadTimeout((int) Duration.ofSeconds(30).toMillis());
            }})
            .build();

    // ==================== 查询 ====================

    @Override
    public List<AgentLlmConfigRespVO> getConfigList() {
        List<AgentLlmConfigDO> list = agentLlmConfigMapper.selectList(
                new QueryWrapper<AgentLlmConfigDO>().orderByDesc("is_default").orderByAsc("id"));
        List<AgentLlmConfigRespVO> result = new ArrayList<>(list.size());
        for (AgentLlmConfigDO config : list) {
            result.add(buildResp(config));
        }
        return result;
    }

    @Override
    public AgentLlmConfigRespVO getConfig(Long id) {
        return buildResp(validateExists(id));
    }

    // ==================== 写操作 ====================

    @Override
    public Long createConfig(AgentLlmConfigSaveReqVO reqVO) {
        validateSaveReq(reqVO);
        validateNameUnique(reqVO.getName(), null);

        AgentLlmConfigDO config = new AgentLlmConfigDO();
        fillFromReq(config, reqVO, true);
        // 第一条自动成为默认：不然用户建完发现助手还是用不了，还得再点一次「设为默认」
        boolean first = agentLlmConfigMapper.selectCount(null) == 0;
        config.setIsDefault(first);
        agentLlmConfigMapper.insert(config);
        return config.getId();
    }

    @Override
    public void updateConfig(AgentLlmConfigSaveReqVO reqVO) {
        if (reqVO.getId() == null) {
            throw exception(AGENT_LLM_CONFIG_NOT_EXISTS);
        }
        AgentLlmConfigDO exists = validateExists(reqVO.getId());
        validateSaveReq(reqVO);
        validateNameUnique(reqVO.getName(), reqVO.getId());

        AgentLlmConfigDO update = new AgentLlmConfigDO();
        update.setId(exists.getId());
        fillFromReq(update, reqVO, false);
        agentLlmConfigMapper.updateById(update);
    }

    @Override
    public void deleteConfig(Long id) {
        AgentLlmConfigDO exists = validateExists(id);
        agentLlmConfigMapper.deleteById(id);
        // 删掉的是默认模型 → 从剩下启用的里挑一条顶上，避免助手直接无模型可用
        if (Boolean.TRUE.equals(exists.getIsDefault())) {
            promoteAnyEnabled();
        }
    }

    @Override
    public void updateEnabled(Long id, Boolean enabled) {
        validateExists(id);
        AgentLlmConfigDO update = new AgentLlmConfigDO();
        update.setId(id);
        update.setEnabled(Boolean.TRUE.equals(enabled));
        agentLlmConfigMapper.updateById(update);
    }

    @Override
    public void setDefault(Long id) {
        AgentLlmConfigDO exists = validateExists(id);
        if (!Boolean.TRUE.equals(exists.getEnabled())) {
            throw exception(AGENT_LLM_DEFAULT_DISABLED, exists.getName());
        }
        // 先全清再置一：只置一的话可能出现两条都 true，助手取到哪条看运气
        UpdateWrapper<AgentLlmConfigDO> clear = new UpdateWrapper<>();
        clear.set("is_default", false).eq("is_default", true);
        agentLlmConfigMapper.update(null, clear);

        AgentLlmConfigDO update = new AgentLlmConfigDO();
        update.setId(id);
        update.setIsDefault(true);
        agentLlmConfigMapper.updateById(update);
    }

    // ==================== 连接测试 ====================

    @Override
    public Map<String, Object> testConnection(Long id) {
        AgentLlmConfigDO config = validateExists(id);
        Map<String, Object> result = new LinkedHashMap<>();
        long start = System.currentTimeMillis();
        try {
            if (StrUtil.isBlank(config.getBaseUrl()) || StrUtil.isBlank(config.getModel())) {
                result.put("success", false);
                result.put("message", "接口地址或模型名为空，先补全再测");
                return result;
            }
            // 第一家能问「你有哪些模型」的是 /models；不少国内厂商也实现了。
            Integer modelCount = tryListModels(config);
            String via = "GET /models";
            if (modelCount == null) {
                // /models 不通就退一步：发一次最小对话，能回一句就算通
                String reply = tryMinimalChat(config);
                via = "POST /chat/completions";
                result.put("reply", reply);
            }
            result.put("success", true);
            result.put("via", via);
            result.put("latencyMs", System.currentTimeMillis() - start);
            result.put("message", modelCount == null
                    ? "连接成功，模型已响应"
                    : "连接成功，可用模型 " + modelCount + " 个");
            if (modelCount != null) {
                result.put("modelCount", modelCount);
            }
        } catch (Exception ex) {
            result.put("success", false);
            result.put("latencyMs", System.currentTimeMillis() - start);
            result.put("message", brief(ex.getMessage()));
            log.warn("[testConnection] 模型 {} 连接失败: {}", config.getName(), ex.getMessage());
        }
        return result;
    }

    /** 返回 null 表示该端点不可用（不是致命错误，调用方会退回最小对话） */
    private Integer tryListModels(AgentLlmConfigDO config) {
        String body = testClient.get()
                .uri(join(config.getBaseUrl(), "/models"))
                .headers(h -> applyAuth(h, config))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, resp) -> {
                })
                .body(String.class);
        if (StrUtil.isBlank(body)) {
            return null;
        }
        try {
            Object data = JsonUtils.parseObject(body, Map.class).get("data");
            return data instanceof List<?> list ? list.size() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String tryMinimalChat(AgentLlmConfigDO config) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", config.getModel());
        payload.put("messages", List.of(Map.of("role", "user", "content", "ping")));
        payload.put("max_tokens", 8);
        payload.put("stream", false);
        String body = testClient.post()
                .uri(join(config.getBaseUrl(), "/chat/completions"))
                .headers(h -> applyAuth(h, config))
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(String.class);
        return brief(body);
    }

    private void applyAuth(HttpHeaders headers, AgentLlmConfigDO config) {
        if (StrUtil.isNotBlank(config.getApiKey())) {
            headers.setBearerAuth(config.getApiKey());
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
    }

    @Override
    public List<AgentLlmProviderRespVO> getProviders() {
        return PROVIDERS;
    }

    // ==================== 内部方法 ====================

    private AgentLlmConfigDO validateExists(Long id) {
        if (id == null) {
            throw exception(AGENT_LLM_CONFIG_NOT_EXISTS);
        }
        // 不用 selectOne：MP + PG 下 selectOne 有 statement closed 的历史问题，统一 selectList + LIMIT 1
        List<AgentLlmConfigDO> list = agentLlmConfigMapper.selectList(
                new QueryWrapper<AgentLlmConfigDO>().eq("id", id).last("LIMIT 1"));
        if (list.isEmpty()) {
            throw exception(AGENT_LLM_CONFIG_NOT_EXISTS);
        }
        return list.get(0);
    }

    private void validateNameUnique(String name, Long excludeId) {
        QueryWrapper<AgentLlmConfigDO> query = new QueryWrapper<AgentLlmConfigDO>()
                .eq("name", StrUtil.trim(name)).last("LIMIT 1");
        if (excludeId != null) {
            query.ne("id", excludeId);
        }
        if (!agentLlmConfigMapper.selectList(query).isEmpty()) {
            throw exception(AGENT_LLM_NAME_DUPLICATE, name);
        }
    }

    /** 业务校验集中在 Service：注解报「参数校验失败」用户看不懂，这里报具体原因 */
    private void validateSaveReq(AgentLlmConfigSaveReqVO reqVO) {
        if (StrUtil.isBlank(reqVO.getName())) {
            throw exception(AGENT_LLM_NAME_BLANK);
        }
        if (!PROVIDER_MAP.containsKey(reqVO.getProvider())) {
            throw exception(AGENT_LLM_PROVIDER_INVALID, reqVO.getProvider());
        }
        if (StrUtil.isBlank(reqVO.getBaseUrl())) {
            throw exception(AGENT_LLM_BASE_URL_BLANK);
        }
        String baseUrl = reqVO.getBaseUrl().trim();
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            throw exception(AGENT_LLM_BASE_URL_INVALID);
        }
        if (StrUtil.isBlank(reqVO.getModel())) {
            throw exception(AGENT_LLM_MODEL_BLANK);
        }
        String deployType = StrUtil.blankToDefault(reqVO.getDeployType(), "cloud");
        if (!"cloud".equals(deployType) && !"local".equals(deployType)) {
            throw exception(AGENT_LLM_DEPLOY_TYPE_INVALID);
        }
        if (reqVO.getTemperature() != null) {
            BigDecimal t = reqVO.getTemperature();
            if (t.compareTo(BigDecimal.ZERO) < 0 || t.compareTo(new BigDecimal("2")) > 0) {
                throw exception(AGENT_LLM_TEMPERATURE_INVALID);
            }
        }
        if (reqVO.getMaxTokens() != null) {
            int mt = reqVO.getMaxTokens();
            if (mt < 64 || mt > 32768) {
                throw exception(AGENT_LLM_MAX_TOKENS_INVALID);
            }
        }
        // 工具白名单必须来自内置目录：乱填会让助手以为有能力，调用时才炸
        if (reqVO.getAllowedTools() != null && !reqVO.getAllowedTools().isEmpty()) {
            List<String> known = agentKeyService.getToolCatalog().stream()
                    .map(AgentToolCatalogRespVO::getToolName).toList();
            for (String tool : reqVO.getAllowedTools()) {
                if (!known.contains(tool)) {
                    throw exception(AGENT_LLM_TOOL_INVALID, tool);
                }
            }
        }
    }

    private void fillFromReq(AgentLlmConfigDO config, AgentLlmConfigSaveReqVO reqVO, boolean isCreate) {
        config.setName(StrUtil.trim(reqVO.getName()));
        config.setProvider(reqVO.getProvider());
        config.setDeployType(StrUtil.blankToDefault(reqVO.getDeployType(), "cloud"));
        config.setBaseUrl(trimTrailingSlash(reqVO.getBaseUrl()));
        config.setModel(StrUtil.trim(reqVO.getModel()));
        config.setTemperature(reqVO.getTemperature() == null ? new BigDecimal("0.3") : reqVO.getTemperature());
        config.setMaxTokens(reqVO.getMaxTokens() == null ? 1024 : reqVO.getMaxTokens());
        config.setSystemPrompt(reqVO.getSystemPrompt());
        config.setRemark(reqVO.getRemark());
        config.setEnabled(reqVO.getEnabled() == null ? Boolean.FALSE : reqVO.getEnabled());
        config.setAllowedTools(toJson(reqVO.getAllowedTools()));
        // Key 处理：新建照填；修改时空值或掩码形态都表示「不改」，保留原 Key
        if (isCreate || (StrUtil.isNotBlank(reqVO.getApiKey()) && !reqVO.getApiKey().contains("****"))) {
            config.setApiKey(StrUtil.trim(reqVO.getApiKey()));
        }
    }

    private void promoteAnyEnabled() {
        List<AgentLlmConfigDO> enabled = agentLlmConfigMapper.selectList(
                new QueryWrapper<AgentLlmConfigDO>().eq("enabled", true).orderByAsc("id").last("LIMIT 1"));
        if (enabled.isEmpty()) {
            return;
        }
        AgentLlmConfigDO update = new AgentLlmConfigDO();
        update.setId(enabled.get(0).getId());
        update.setIsDefault(true);
        agentLlmConfigMapper.updateById(update);
    }

    private AgentLlmConfigRespVO buildResp(AgentLlmConfigDO config) {
        AgentLlmConfigRespVO vo = new AgentLlmConfigRespVO();
        vo.setId(config.getId());
        vo.setName(config.getName());
        vo.setProvider(config.getProvider());
        AgentLlmProviderRespVO provider = PROVIDER_MAP.get(config.getProvider());
        vo.setProviderLabel(provider == null ? config.getProvider() : provider.getLabel());
        vo.setDeployType(config.getDeployType());
        vo.setIsDefault(config.getIsDefault());
        vo.setEnabled(config.getEnabled());
        vo.setBaseUrl(config.getBaseUrl());
        vo.setApiKeyConfigured(StrUtil.isNotBlank(config.getApiKey()));
        vo.setApiKeyMask(mask(config.getApiKey()));
        vo.setModel(config.getModel());
        vo.setTemperature(config.getTemperature());
        vo.setMaxTokens(config.getMaxTokens());
        vo.setSystemPrompt(config.getSystemPrompt());
        vo.setRemark(config.getRemark());
        vo.setCreateTime(config.getCreateTime());
        vo.setUpdateTime(config.getUpdateTime());

        List<String> tools = parseTools(config.getAllowedTools());
        vo.setAllowedTools(tools);
        if (!tools.isEmpty()) {
            Map<String, String> labelMap = new LinkedHashMap<>();
            for (AgentToolCatalogRespVO item : agentKeyService.getToolCatalog()) {
                labelMap.put(item.getToolName(), item.getLabel());
            }
            vo.setAllowedToolLabels(tools.stream().map(t -> labelMap.getOrDefault(t, t)).toList());
        }
        return vo;
    }

    /** 只回尾号 4 位。整串外发过一次就等于泄露，日志/浏览器缓存都可能留存 */
    private String mask(String apiKey) {
        if (StrUtil.isBlank(apiKey)) {
            return null;
        }
        String key = apiKey.trim();
        if (key.length() <= 4) {
            return "****";
        }
        return "****" + key.substring(key.length() - 4);
    }

    private String toJson(List<String> tools) {
        if (tools == null || tools.isEmpty()) {
            return null;
        }
        return JsonUtils.toJsonString(tools);
    }

    private List<String> parseTools(String json) {
        if (StrUtil.isBlank(json)) {
            return List.of();
        }
        try {
            List<String> list = JsonUtils.parseArray(json, String.class);
            return list == null ? List.of() : list;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private static String join(String baseUrl, String path) {
        String base = trimTrailingSlash(baseUrl);
        return base.endsWith(path) ? base : base + path;
    }

    private static String trimTrailingSlash(String url) {
        if (url == null) {
            return null;
        }
        String s = url.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static String brief(String s) {
        if (s == null) {
            return "无返回内容";
        }
        String one = s.replaceAll("\\s+", " ").trim();
        return one.length() > 200 ? one.substring(0, 200) + "…" : one;
    }
}
