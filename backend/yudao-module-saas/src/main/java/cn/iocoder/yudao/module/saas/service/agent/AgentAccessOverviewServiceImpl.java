/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentAccessOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentApiKeyDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentLlmConfigDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentToolDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentApiKeyMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentLlmConfigMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentToolMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Agent 工具权限总览实现：4 次查询（目录 / Key / 授权行 / 模型配置） + 内存合并。
 */
@Service
@Slf4j
public class AgentAccessOverviewServiceImpl implements AgentAccessOverviewService {

    /** agent_api_key.status：0 正常 */
    private static final int KEY_STATUS_ENABLED = 0;

    @Resource
    private AgentKeyService agentKeyService;
    @Resource
    private AgentApiKeyMapper apiKeyMapper;
    @Resource
    private AgentToolMapper toolMapper;
    @Resource
    private AgentLlmConfigMapper llmConfigMapper;

    @Override
    public AgentAccessOverviewRespVO getOverview() {
        List<AgentToolCatalogRespVO> catalog = agentKeyService.getToolCatalog();

        // 1) API Key：robotUserId -> 备注名（同名账号多把 Key 时保留第一把的展示名即可，这里是只读总览）
        List<AgentApiKeyDO> keys = apiKeyMapper.selectList();
        Map<Long, String> keyNameByRobot = new HashMap<>();
        int enabledKeyCount = 0;
        for (AgentApiKeyDO key : keys) {
            if (Integer.valueOf(KEY_STATUS_ENABLED).equals(key.getStatus())) {
                enabledKeyCount++;
                keyNameByRobot.putIfAbsent(key.getRobotUserId(),
                        key.getName() == null || key.getName().isBlank() ? key.getKeyPrefix() : key.getName());
            }
        }

        // 2) agent_tool 授权行：toolName -> 授权的机器人账号名
        Map<String, Set<String>> grantedKeysByTool = new LinkedHashMap<>();
        for (AgentToolDO grant : toolMapper.selectList()) {
            if (!Boolean.TRUE.equals(grant.getEnabled())) {
                continue;
            }
            String keyName = keyNameByRobot.get(grant.getRobotUserId());
            if (keyName == null) {
                // 授权指向的机器人账号下没有启用中的 Key：对实际调用没有影响，不计入
                continue;
            }
            grantedKeysByTool.computeIfAbsent(grant.getToolName(), k -> new HashSet<>()).add(keyName);
        }

        // 3) 启用中的模型配置：解析每个配置实际放行的工具集合
        List<AgentLlmConfigDO> configs = llmConfigMapper.selectList();
        List<LlmScope> enabledScopes = new ArrayList<>();
        for (AgentLlmConfigDO config : configs) {
            if (Boolean.TRUE.equals(config.getEnabled())) {
                enabledScopes.add(new LlmScope(config.getName(), parseAllowedTools(config)));
            }
        }

        AgentAccessOverviewRespVO resp = new AgentAccessOverviewRespVO();
        resp.setKeyCount(keys.size());
        resp.setEnabledKeyCount(enabledKeyCount);
        resp.setEnabledLlmCount(enabledScopes.size());

        List<AgentAccessOverviewRespVO.ToolItem> items = new ArrayList<>(catalog.size());
        for (AgentToolCatalogRespVO tool : catalog) {
            AgentAccessOverviewRespVO.ToolItem item = new AgentAccessOverviewRespVO.ToolItem();
            item.setToolName(tool.getToolName());
            item.setLabel(tool.getLabel());
            item.setModule(tool.getModule());
            item.setModuleName(tool.getModuleName());
            item.setModuleEnabled(tool.getModuleEnabled());
            item.setRiskLevel(tool.getRiskLevel());
            item.setNeedConfirm(tool.getNeedConfirm());

            boolean minimalSetAllowed = "low".equalsIgnoreCase(tool.getRiskLevel())
                    && !Boolean.TRUE.equals(tool.getNeedConfirm());
            item.setChatDefault(minimalSetAllowed);

            boolean moduleEnabled = !Boolean.FALSE.equals(tool.getModuleEnabled());
            List<String> configNames = new ArrayList<>();
            for (LlmScope scope : enabledScopes) {
                boolean allowed = scope.allowedTools().isEmpty()
                        ? minimalSetAllowed
                        : scope.allowedTools().contains(tool.getToolName());
                if (allowed) {
                    configNames.add(scope.configName());
                }
            }
            item.setChatExposed(moduleEnabled && !configNames.isEmpty());
            item.setChatConfigNames(configNames);

            Set<String> keyNames = grantedKeysByTool.getOrDefault(tool.getToolName(), Set.of());
            item.setKeyGrantCount(keyNames.size());
            item.setKeyNames(new ArrayList<>(keyNames));
            items.add(item);
        }
        resp.setTools(items);
        return resp;
    }

    /** 一份启用中的模型配置实际放行哪些工具（空集合 = 走最小集规则） */
    private record LlmScope(String configName, List<String> allowedTools) {
    }

    private List<String> parseAllowedTools(AgentLlmConfigDO config) {
        if (config.getAllowedTools() == null || config.getAllowedTools().isBlank()) {
            return List.of();
        }
        try {
            List<String> list = JsonUtils.parseArray(config.getAllowedTools(), String.class);
            return list == null ? List.of() : list;
        } catch (Exception e) {
            // 与 AgentChatServiceImpl.parseAllowedTools 口径一致：坏数据按「不限制」的最小集处理
            log.warn("[parseAllowedTools][模型配置({}) 的 allowed_tools 不是合法 JSON 数组，按最小集处理]",
                    config.getName());
            return List.of();
        }
    }
}