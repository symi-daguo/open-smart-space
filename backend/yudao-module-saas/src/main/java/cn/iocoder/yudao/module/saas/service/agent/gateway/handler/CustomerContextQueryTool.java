/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.hutool.core.util.DesensitizedUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.customer.CustomerContextService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * customer.context.query —— 客户 360 上下文（只读，低风险）
 *
 * <p>一次返回：客户基础信息（手机号脱敏）+ 关联项目 + 接待登记（含需求确认单与语音转写正文/校对稿/摘要）
 * + 需求确认单 + 最近问答归档。外部 Agent 拿到客户编号/手机号后可直接据此做专业问答，
 * 不必逐个工具拼数据。品牌资料/标准/政策口径仍应另调 kb.search。
 */
@Component
public class CustomerContextQueryTool implements AgentToolHandler {

    @Resource
    private CustomerContextService customerContextService;

    @Override
    public String toolName() {
        return "customer.context.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long customerId = ctx.optLong(params, "customerId");
        String mobile = ctx.optString(params, "mobile");
        String name = ctx.optString(params, "name");
        if (customerId == null && StrUtil.isBlank(mobile) && StrUtil.isBlank(name)) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                    .exception(cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID,
                            "customerId/mobile/name", "至少填一个用于定位客户");
        }
        CustomerDO customer = customerContextService.locate(customerId, mobile, name);
        Map<String, Object> data = new LinkedHashMap<>();
        String paramsText = "customer.context.query|customer=" + customerId
                + "|mobile=" + (StrUtil.isBlank(mobile) ? "" : DesensitizedUtil.mobilePhone(mobile.trim()))
                + "|name=" + name;
        if (customer == null) {
            data.put("found", false);
            data.put("message", "未找到匹配客户；请确认手机号或姓名，或先 customer.query 查重/ customer.create 建档");
            return AgentToolResult.ofQuery(data, paramsText);
        }
        Map<String, Object> context = customerContextService.buildContext(customer.getId());
        data.put("found", true);
        data.putAll(context);
        return AgentToolResult.ofQuery(data, paramsText);
    }
}