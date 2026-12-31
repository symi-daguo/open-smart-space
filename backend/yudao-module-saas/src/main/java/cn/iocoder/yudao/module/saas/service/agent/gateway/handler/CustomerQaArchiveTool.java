/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.customer.CustomerContextService;
import cn.iocoder.yudao.module.saas.service.customer.QaArchiveService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * customer.qa.archive —— 将一次问答归档到客户/项目（写操作，中风险）
 *
 * <p>外部 Agent（豆包工作 / 豆包手机 / 其他 MCP 客户端）完成专业问答后调用本工具，
 * 把「问题 + 回答 + 引用来源」落到 crm_qa_archive；项目负责人可在客户旅程、接待详情、
 * 问答归档列表与 customer.context.query / customer.qa.list 中长期查看与溯源。
 *
 * <p>source 由通道固定为 mcp（不信任入参）；可通过 customerId / mobile / name 任一方式定位客户，
 * 也可只传 projectId 由项目反推客户。写前按机器人账号数据范围校验门店归属。
 */
@Component
public class CustomerQaArchiveTool implements AgentToolHandler {

    @Resource
    private CustomerContextService customerContextService;
    @Resource
    private QaArchiveService qaArchiveService;

    @Override
    public String toolName() {
        return "customer.qa.archive";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        String question = ctx.requireString(params, "question");
        String answer = ctx.requireString(params, "answer");
        Long customerId = ctx.optLong(params, "customerId");
        Long projectId = ctx.optLong(params, "projectId");
        String mobile = ctx.optString(params, "mobile");
        String name = ctx.optString(params, "name");
        if (customerId == null && projectId == null && StrUtil.isBlank(mobile) && StrUtil.isBlank(name)) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil
                    .exception(cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID,
                            "customerId/mobile/name/projectId", "至少填一个用于定位归档归属");
        }
        if (customerId == null && (StrUtil.isNotBlank(mobile) || StrUtil.isNotBlank(name))) {
            CustomerDO customer = customerContextService.locate(null, mobile, name);
            if (customer == null) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                        "未找到匹配客户，无法归档；请先核对客户编号/手机号，或先建档");
            }
            customerId = customer.getId();
        }
        QaArchiveSaveReqVO reqVO = new QaArchiveSaveReqVO();
        reqVO.setCustomerId(customerId);
        reqVO.setProjectId(projectId);
        reqVO.setReceptionId(ctx.optLong(params, "receptionId"));
        reqVO.setQuestion(question);
        reqVO.setAnswer(answer);
        reqVO.setRefs(refsToJson(params.get("refs")));
        Long archiveId = qaArchiveService.create(reqVO, QaArchiveService.SOURCE_MCP, ctx.getRobotUserId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("archiveId", archiveId);
        data.put("customerId", customerId);
        data.put("projectId", projectId);
        data.put("source", QaArchiveService.SOURCE_MCP);
        data.put("message", "已归档到客户问答记录，项目负责人可在客户旅程与问答归档中查看");
        String paramsText = "customer.qa.archive|customer=" + customerId + "|project=" + projectId
                + "|reception=" + reqVO.getReceptionId();
        return AgentToolResult.ofWrite(data, archiveId, paramsText);
    }

    /** refs 允许 JSON 字符串、数组或对象；其它情况按空处理，避免把非 JSON 文本塞进 jsonb 列 */
    private static String refsToJson(Object refs) {
        if (refs == null) return null;
        if (refs instanceof String s) {
            if (StrUtil.isBlank(s)) return null;
            try {
                return JSONUtil.toJsonStr(JSONUtil.parse(s.trim()));
            } catch (Exception e) {
                return null;
            }
        }
        try {
            return JSONUtil.toJsonStr(refs);
        } catch (Exception e) {
            return null;
        }
    }
}