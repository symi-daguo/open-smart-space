/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.controller.admin.verify.vo.VerifyVO;
import cn.iocoder.yudao.module.saas.service.verify.VerifyService;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * verify.code.consume —— 核销一个码（写，需确认）
 *
 * <p>为什么标 needConfirm：核销是不可逆的现场动作，误核一个码就等于让一个人失去入场资格。
 * 租户取调用上下文里的，不接受外部传 —— 否则可能核到别的租户的码。
 */
@Component
public class VerifyCodeConsumeTool implements AgentToolHandler {

    @Resource
    private VerifyService verifyService;

    @Override
    public String toolName() {
        return "verify.code.consume";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        VerifyVO.ConsumeReq req = new VerifyVO.ConsumeReq();
        // 租户只能来自调用上下文，不能由参数指定
        req.setTenantId(ctx.getTenantId());
        req.setCode(ctx.requireString(params, "code"));
        req.setUsedBy(ctx.optString(params, "usedBy"));
        req.setRemark(ctx.optString(params, "remark"));
        VerifyVO.ConsumeResp resp = verifyService.consume(req);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("code", resp.getCode());
        data.put("batchName", resp.getBatchName());
        data.put("usedCount", resp.getUsedCount());
        data.put("totalCount", resp.getTotalCount());
        return AgentToolResult.ofWrite(data, null,
                "核销码 " + resp.getCode() + "，批次 " + resp.getBatchName()
                        + "，进度 " + resp.getUsedCount() + "/" + resp.getTotalCount());
    }
}
