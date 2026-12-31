/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.dal.dataobject.verify.VerifyBatchDO;
import cn.iocoder.yudao.module.saas.service.verify.VerifyService;

import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * verify.stat —— 查核销码批次与统计（只读）
 *
 * <p>不传 batchId 返回批次列表；传了返回该批统计与最近 20 个码，够现场快速核对。
 */
@Component
public class VerifyStatTool implements AgentToolHandler {

    @Resource
    private VerifyService verifyService;

    @Override
    public String toolName() {
        return "verify.stat";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        Long batchId = ctx.optLong(params, "batchId");
        if (batchId == null) {
            List<VerifyBatchDO> list = verifyService.getBatchList();
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("total", list.size());
            data.put("batches", list);
            return AgentToolResult.ofQuery(data, "查询核销码批次，共 " + list.size() + " 个");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("statistics", verifyService.statistics(batchId));
        data.put("sample", verifyService.getCodeList(batchId).stream().limit(20).toList());
        return AgentToolResult.ofQuery(data, "查询批次 " + batchId + " 的核销统计");
    }
}
