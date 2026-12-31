/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;

import java.util.Map;

/**
 * 客户 360 上下文 Service
 *
 * <p>同一份聚合结果同时服务两条链路：
 * <ul>
 *   <li>外部 Agent 经 MCP 调 {@code customer.context.query} 做专业问答（含接待转写正文 / 需求 / 项目 / 问答归档）；</li>
 *   <li>站内 AI 助手对话绑定客户时，把精简文本注入系统提示词。</li>
 * </ul>
 */
public interface CustomerContextService {

    /**
     * 定位客户：按 customerId 优先，其次手机号精确匹配，其次姓名模糊匹配（均按当前账号数据范围收束）
     *
     * @return 客户；未命中返回 null
     */
    CustomerDO locate(Long customerId, String mobile, String name);

    /**
     * 汇总客户 360 上下文（Map 可直接序列化给 Agent）
     *
     * @throws cn.iocoder.yudao.framework.common.exception.ServiceException 客户不存在或越权
     */
    Map<String, Object> buildContext(Long customerId);

    /** 给模型注入的精简文本（客户基础 + 项目 + 接待/转写摘要 + 需求 + 最近问答归档） */
    String buildPromptText(Long customerId, Long projectId);
}