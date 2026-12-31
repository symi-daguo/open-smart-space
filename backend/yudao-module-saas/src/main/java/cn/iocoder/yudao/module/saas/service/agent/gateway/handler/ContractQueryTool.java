/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractRespVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.contract.EleContractService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * contract.query —— 查询电子合同（只读，低风险）
 *
 * <p>只返回对账需要的字段：合同号、标题、客户/项目、金额、状态、签署时间。
 * 不返回 fieldValues（模板自定义字段，可能含身份证号等隐私）与 PDF 地址 ——
 * 机器人要下载合同应该走人工，而不是靠一个查询工具顺带拿到文件。
 */
@Component
public class ContractQueryTool implements AgentToolHandler {

    @Resource
    private EleContractService contractService;

    @Override
    public String toolName() {
        return "contract.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        EleContractPageReqVO reqVO = new EleContractPageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setKeyword(ctx.optString(params, "keyword"));
        reqVO.setStatus(ctx.optInt(params, "status"));
        reqVO.setCustomerId(ctx.optLong(params, "customerId"));
        reqVO.setProjectId(ctx.optLong(params, "projectId"));
        reqVO.setTemplateId(ctx.optLong(params, "templateId"));

        PageResult<EleContractRespVO> page = contractService.getContractPage(reqVO);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (EleContractRespVO contract : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("contractId", contract.getId());
            row.put("contractNo", contract.getContractNo());
            row.put("title", contract.getTitle());
            row.put("customerId", contract.getCustomerId());
            row.put("customerName", contract.getCustomerName());
            row.put("projectId", contract.getProjectId());
            row.put("projectName", contract.getProjectName());
            row.put("contractAmount", contract.getContractAmount());
            row.put("status", contract.getStatus());
            row.put("statusLabel", contract.getStatusLabel());
            row.put("signTime", contract.getSignTime());
            row.put("createTime", contract.getCreateTime());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);

        String paramsText = "contract.query|keyword=" + reqVO.getKeyword()
                + "|status=" + reqVO.getStatus()
                + "|customer=" + reqVO.getCustomerId()
                + "|project=" + reqVO.getProjectId();
        return AgentToolResult.ofQuery(data, paramsText);
    }

}