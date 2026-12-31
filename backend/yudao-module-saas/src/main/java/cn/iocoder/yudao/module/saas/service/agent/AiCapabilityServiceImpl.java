/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiCapabilityRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiCapabilitySaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.ai.AiCapabilityStatusRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentLlmConfigDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.ai.AiCapabilityConfigDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentLlmConfigMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.ai.AiCapabilityConfigMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AI_BASE_URL_INVALID;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AI_CAPABILITY_INVALID;

/**
 * AI 能力配置 Service 实现。
 *
 * <p>三条边界：
 * <ul>
 *   <li>apiKey 只出不进掩码：留空保存保留原值，传 {@code __CLEAR__} 清空，接口永不回传明文；</li>
 *   <li>llm 能力未单独配置时，可由大模型默认启用配置兜底展示；</li>
 *   <li>状态探测：llm 已配置即 available，不主动打外部网络；asr / ocr 探 {@code /health}，
 *       连接超时 500ms，请求超时取 {@code min(timeoutMs, 800ms)}。</li>
 * </ul>
 */
@Slf4j
@Service
public class AiCapabilityServiceImpl implements AiCapabilityService {

    private static final List<String> CAPABILITIES = List.of(
            AiCapabilityConfigDO.CAPABILITY_LLM,
            AiCapabilityConfigDO.CAPABILITY_ASR,
            AiCapabilityConfigDO.CAPABILITY_OCR);

    private static final Map<String, String> CAPABILITY_NAMES = new LinkedHashMap<>();
    static {
        CAPABILITY_NAMES.put(AiCapabilityConfigDO.CAPABILITY_LLM, "大模型");
        CAPABILITY_NAMES.put(AiCapabilityConfigDO.CAPABILITY_ASR, "语音转写 ASR");
        CAPABILITY_NAMES.put(AiCapabilityConfigDO.CAPABILITY_OCR, "票据识别 OCR");
    }

    private static final String CLEAR_KEY = "__CLEAR__";
    private static final int TIMEOUT_MIN = 1000;
    private static final int TIMEOUT_MAX = 120000;
    private static final int DEFAULT_TIMEOUT = 30000;
    private static final int PROBE_CONNECT_TIMEOUT_MS = 500;
    private static final int PROBE_MAX_REQUEST_MS = 800;

    @Resource
    private AiCapabilityConfigMapper capabilityConfigMapper;
    @Resource
    private AgentLlmConfigMapper agentLlmConfigMapper;

    @Override
    public List<AiCapabilityRespVO> list() {
        List<AiCapabilityRespVO> result = new ArrayList<>();
        AgentLlmConfigDO llmFallback = defaultEnabledLlm();
        for (String capability : CAPABILITIES) {
            AiCapabilityConfigDO config = capabilityConfigMapper.selectByCapability(capability);
            boolean fromFallback = false;
            String provider;
            String baseUrl;
            String model;
            String apiKeyMasked;
            boolean configured;
            if (config != null) {
                provider = config.getProvider();
                baseUrl = config.getBaseUrl();
                model = config.getModel();
                apiKeyMasked = mask(config.getApiKey());
                configured = Boolean.TRUE.equals(config.getEnabled()) && StrUtil.isNotBlank(baseUrl);
            } else {
                fromFallback = AiCapabilityConfigDO.CAPABILITY_LLM.equals(capability) && llmFallback != null;
                AgentLlmConfigDO source = fromFallback ? llmFallback : null;
                provider = source == null ? null : source.getProvider();
                baseUrl = source == null ? null : source.getBaseUrl();
                model = source == null ? null : source.getModel();
                apiKeyMasked = source == null ? null : mask(source.getApiKey());
                configured = source != null;
            }

            AiCapabilityRespVO vo = new AiCapabilityRespVO();
            vo.setCapability(capability);
            vo.setCapabilityName(CAPABILITY_NAMES.get(capability));
            vo.setProvider(provider);
            vo.setBaseUrl(baseUrl);
            vo.setModel(model);
            vo.setApiKeyMasked(apiKeyMasked);
            vo.setTimeoutMs(config == null ? DEFAULT_TIMEOUT : config.getTimeoutMs());
            vo.setEnabled(config == null ? Boolean.FALSE : config.getEnabled());
            vo.setConfigured(configured);
            vo.setExtra(config == null ? null : config.getExtraJson());
            vo.setRemark(config == null ? null : config.getRemark());
            vo.setUpdateTime(config == null ? null : config.getUpdateTime());
            result.add(vo);
        }
        return result;
    }

    @Override
    public Boolean save(AiCapabilitySaveReqVO reqVO) {
        String capability = reqVO.getCapability() == null ? null : reqVO.getCapability().trim();
        if (!CAPABILITIES.contains(capability)) {
            throw exception(AI_CAPABILITY_INVALID);
        }
        if (StrUtil.isNotBlank(reqVO.getBaseUrl())
                && !reqVO.getBaseUrl().startsWith("http://") && !reqVO.getBaseUrl().startsWith("https://")) {
            throw exception(AI_BASE_URL_INVALID);
        }

        int timeoutMs = reqVO.getTimeoutMs() == null ? DEFAULT_TIMEOUT : reqVO.getTimeoutMs();
        timeoutMs = Math.min(TIMEOUT_MAX, Math.max(TIMEOUT_MIN, timeoutMs));
        boolean enabled = Boolean.TRUE.equals(reqVO.getEnabled());

        AiCapabilityConfigDO existing = capabilityConfigMapper.selectByCapability(capability);
        AiCapabilityConfigDO record = existing == null ? new AiCapabilityConfigDO() : existing;
        record.setCapability(capability);
        record.setProvider(trim(reqVO.getProvider(), 32));
        record.setBaseUrl(StrUtil.isBlank(reqVO.getBaseUrl()) ? null : reqVO.getBaseUrl().trim());
        record.setModel(trim(reqVO.getModel(), 96));
        record.setTimeoutMs(timeoutMs);
        record.setEnabled(enabled);
        record.setExtraJson(trim(reqVO.getExtra(), 2000));
        record.setRemark(trim(reqVO.getRemark(), 255));

        // apiKey：留空保留原值；__CLEAR__ 清空；其余视为新 Key 落库（加密处理器）
        if (StrUtil.isNotBlank(reqVO.getApiKey())) {
            record.setApiKey(CLEAR_KEY.equals(reqVO.getApiKey()) ? null : reqVO.getApiKey().trim());
        }

        if (existing == null) {
            capabilityConfigMapper.insert(record);
        } else {
            capabilityConfigMapper.updateById(record);
        }
        return Boolean.TRUE;
    }

    @Override
    public AiCapabilityStatusRespVO status() {
        AiCapabilityStatusRespVO resp = new AiCapabilityStatusRespVO();
        resp.setCheckedAt(LocalDateTime.now());

        AgentLlmConfigDO llmFallback = defaultEnabledLlm();
        AiCapabilityConfigDO llmConfig = capabilityConfigMapper.selectByCapability(AiCapabilityConfigDO.CAPABILITY_LLM);
        resp.setLlm(buildLlmItem(llmConfig, llmFallback));
        resp.setAsr(buildProbedItem(AiCapabilityConfigDO.CAPABILITY_ASR));
        resp.setOcr(buildProbedItem(AiCapabilityConfigDO.CAPABILITY_OCR));
        return resp;
    }

    // ==================== 内部方法 ====================

    private AiCapabilityStatusRespVO.StatusItem buildLlmItem(AiCapabilityConfigDO config, AgentLlmConfigDO fallback) {
        boolean configured = config != null && Boolean.TRUE.equals(config.getEnabled()) && StrUtil.isNotBlank(config.getBaseUrl());
        if (!configured && fallback != null) {
            configured = Boolean.TRUE.equals(fallback.getEnabled()) && StrUtil.isNotBlank(fallback.getBaseUrl());
        }
        String provider = config != null ? config.getProvider() : (fallback == null ? null : fallback.getProvider());
        String model = config != null ? config.getModel() : (fallback == null ? null : fallback.getModel());
        AiCapabilityStatusRespVO.StatusItem item = new AiCapabilityStatusRespVO.StatusItem();
        item.setProvider(provider);
        item.setModel(model);
        if (!configured) {
            item.setStatus("not_configured");
            item.setStatusText("未配置");
            return item;
        }
        // llm 已配置即视为可用，不主动探测外部网络
        item.setStatus("available");
        item.setStatusText("已连接");
        return item;
    }

    private AiCapabilityStatusRespVO.StatusItem buildProbedItem(String capability) {
        AiCapabilityConfigDO config = capabilityConfigMapper.selectByCapability(capability);
        AiCapabilityStatusRespVO.StatusItem item = new AiCapabilityStatusRespVO.StatusItem();
        item.setProvider(config == null ? null : config.getProvider());
        item.setModel(config == null ? null : config.getModel());
        boolean enabled = config != null && Boolean.TRUE.equals(config.getEnabled());
        String baseUrl = config == null ? null : config.getBaseUrl();
        if (!enabled || StrUtil.isBlank(baseUrl)) {
            item.setStatus("not_configured");
            item.setStatusText("未配置");
            return item;
        }

        int timeoutMs = config.getTimeoutMs() == null ? DEFAULT_TIMEOUT : config.getTimeoutMs();
        long requestTimeout = Math.min(timeoutMs, PROBE_MAX_REQUEST_MS);
        long start = System.currentTimeMillis();
        try {
            // 与接待转写一致：extraJson 里显式开启 insecureTls 时，本地自签 HTTPS 探活才跳过证书校验
            java.net.HttpURLConnection conn = openProbeConnection(joinHealthUrl(baseUrl), (int) requestTimeout,
                    config != null && config.getExtraJson() != null && config.getExtraJson().contains("insecureTls")
                            && config.getExtraJson().replace(" ", "").contains("\"insecureTls\":true"));
            try {
                conn.setRequestMethod("GET");
                int statusCode = conn.getResponseCode();
                long latency = System.currentTimeMillis() - start;
                if (statusCode >= 200 && statusCode < 300) {
                    item.setStatus("available");
                    item.setStatusText("已连接");
                    item.setLatencyMs(latency);
                } else {
                    item.setStatus("unavailable");
                    item.setStatusText("不可用");
                }
            } finally {
                conn.disconnect();
            }
        } catch (RuntimeException | java.io.IOException e) {
            log.warn("[buildProbedItem][探测 {} /health 失败] capability={}", e.getMessage(), capability);
            item.setStatus("unavailable");
            item.setStatusText("不可用");
        }
        return item;
    }

    private AgentLlmConfigDO defaultEnabledLlm() {
        List<AgentLlmConfigDO> list = agentLlmConfigMapper.selectList(
                new QueryWrapper<AgentLlmConfigDO>().eq("enabled", true)
                        .orderByDesc("is_default").orderByAsc("id").last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private static java.net.HttpURLConnection openProbeConnection(String url, int timeoutMs, boolean insecureTls)
            throws java.io.IOException {
        java.net.HttpURLConnection conn = (java.net.HttpURLConnection) URI.create(url).toURL().openConnection();
        conn.setConnectTimeout(PROBE_CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(timeoutMs);
        if (conn instanceof javax.net.ssl.HttpsURLConnection https && insecureTls) {
            try {
                javax.net.ssl.SSLContext ctx = javax.net.ssl.SSLContext.getInstance("TLS");
                ctx.init(null, new javax.net.ssl.TrustManager[]{new javax.net.ssl.X509TrustManager() {
                    @Override public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                        return new java.security.cert.X509Certificate[0];
                    }
                    @Override public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) { }
                    @Override public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) { }
                }}, new java.security.SecureRandom());
                https.setSSLSocketFactory(ctx.getSocketFactory());
                https.setHostnameVerifier((hostname, session) -> true);
            } catch (Exception e) {
                throw new java.io.IOException("insecureTls 初始化失败", e);
            }
        }
        return conn;
    }

    private static String joinHealthUrl(String baseUrl) {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base + "/health";
    }

    /** 只回尾号 4 位；太短显示 ****；空返回 null */
    private static String mask(String apiKey) {
        if (StrUtil.isBlank(apiKey)) {
            return null;
        }
        String key = apiKey.trim();
        if (key.length() <= 4) {
            return "****";
        }
        return "****" + key.substring(key.length() - 4);
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
