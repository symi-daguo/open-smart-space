/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.agent;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentLlmConfigDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 助手模型配置 Mapper
 *
 * 用 BaseMapperX（继承 MP），租户条件由拦截器按 DO 自动补 —— 不手写 tenant_id。
 */
@Mapper
public interface AgentLlmConfigMapper extends BaseMapperX<AgentLlmConfigDO> {
}
