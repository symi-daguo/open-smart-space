/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentLlmConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentLlmConfigSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentLlmProviderRespVO;

import java.util.List;
import java.util.Map;

/**
 * 大模型配置 Service
 *
 * 一个租户可以有多条配置（云端 + 本地混用），其中一条是默认。
 * 助手对话取默认的那条；没默认就取第一条启用的。
 */
public interface AgentLlmConfigService {

    /** 全部配置（不传 enabled 过滤，管理页要看到停用的那些） */
    List<AgentLlmConfigRespVO> getConfigList();

    AgentLlmConfigRespVO getConfig(Long id);

    Long createConfig(AgentLlmConfigSaveReqVO reqVO);

    void updateConfig(AgentLlmConfigSaveReqVO reqVO);

    void deleteConfig(Long id);

    /** 启用/停用。停用默认模型时，默认标记留在原地但助手会跳过它 */
    void updateEnabled(Long id, Boolean enabled);

    /** 设为默认（同租户唯一） */
    void setDefault(Long id);

    /**
     * 连接测试：先打 /models，不通再试一次最小 chat completion。
     *
     * 返回 latencyMs / message / modelCount，失败时 success=false 且带原始错误摘要 ——
     * 让用户能分清「Key 错」「地址错」「模型名错」。
     */
    Map<String, Object> testConnection(Long id);

    /** 厂商预设目录（国内外 + 本地），供前端「选厂商自动填表」 */
    List<AgentLlmProviderRespVO> getProviders();
}
