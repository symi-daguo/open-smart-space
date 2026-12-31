/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.hutool.core.util.DesensitizedUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersalePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleRespVO;
import cn.iocoder.yudao.module.saas.service.aftersale.AftersaleService;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * aftersale.ticket.query —— 查询售后工单（只读，低风险）
 *
 * <p>联系电话做中间四位脱敏：工单排查只需要「联系得上谁」，
 * 机器人没有理由拿到完整手机号；完整号码在后台工单详情里，人工按权限看。
 */
@Component
public class AftersaleTicketQueryTool implements AgentToolHandler {

    @Resource
    private AftersaleService aftersaleService;

    @Override
    public String toolName() {
        return "aftersale.ticket.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        AftersalePageReqVO reqVO = new AftersalePageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setStatus(ctx.optInt(params, "status"));
        reqVO.setAssignUserId(ctx.optLong(params, "assignUserId"));
        reqVO.setCustomerId(ctx.optLong(params, "customerId"));
        reqVO.setTypeId(ctx.optLong(params, "typeId"));
        reqVO.setKeyword(ctx.optString(params, "keyword"));

        PageResult<AftersaleRespVO> page = aftersaleService.getAftersalePage(reqVO);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (AftersaleRespVO ticket : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("ticketId", ticket.getId());
            row.put("ticketNo", ticket.getTicketNo());
            row.put("customerId", ticket.getCustomerId());
            row.put("customerName", ticket.getCustomerName());
            row.put("contactName", ticket.getContactName());
            row.put("contactPhone", maskPhone(ticket.getContactPhone()));
            row.put("typeName", ticket.getTypeName());
            row.put("problemDesc", StrUtil.maxLength(ticket.getProblemDesc(), 120));
            row.put("status", ticket.getStatus());
            row.put("urgency", ticket.getUrgency());
            row.put("assignUserId", ticket.getAssignUserId());
            row.put("assignUserName", ticket.getAssignUserName());
            row.put("createTime", ticket.getCreateTime());
            row.put("finishTime", ticket.getFinishTime());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);

        String paramsText = "aftersale.ticket.query|keyword=" + reqVO.getKeyword()
                + "|status=" + reqVO.getStatus()
                + "|customer=" + reqVO.getCustomerId()
                + "|assignee=" + reqVO.getAssignUserId();
        return AgentToolResult.ofQuery(data, paramsText);
    }

    private static String maskPhone(String phone) {
        if (StrUtil.isBlank(phone) || phone.length() < 7) {
            return phone;
        }
        return DesensitizedUtil.mobilePhone(phone);
    }

}