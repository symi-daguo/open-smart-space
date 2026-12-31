/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.customer.CustomerService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * customer.create —— 新建客户（写，中风险）。
 *
 * <p><b>风险定 medium 而不是 high</b>：写一条客户档案不涉及钱、不可撤回成本低
 * （删掉即可），和 finance.voucher 那种影响账目的动作不是一回事。
 *
 * <p><b>必填 name / phone / deptId 三个</b>：
 * <ul>
 *   <li>name + phone 是业务主键——重复客户靠这两个字段认</li>
 *   <li>deptId 是业务硬校验（客户必须归属门店），
 *       不传会直接被 Service 拒，与其让调用方踩一次错，不如在这里就要求带上</li>
 * </ul>
 *
 * <p>返回体里带 customerId，写操作必须给 bizId 供审计追溯。
 */
@Component
public class CustomerCreateTool implements AgentToolHandler {

    @Resource
    private CustomerService customerService;

    @Override
    public String toolName() {
        return "customer.create";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        CustomerSaveReqVO reqVO = new CustomerSaveReqVO();
        reqVO.setName(ctx.requireString(params, "name"));
        reqVO.setPhone(ctx.requireString(params, "phone"));
        reqVO.setDeptId(ctx.requireLong(params, "deptId"));

        // 以下都是选填，不传就留空由业务默认
        reqVO.setCompanyName(ctx.optString(params, "companyName"));
        reqVO.setProjectName(ctx.optString(params, "projectName"));
        reqVO.setAddress(ctx.optString(params, "address"));
        reqVO.setStatus(ctx.optInt(params, "status"));
        reqVO.setLevel(ctx.optInt(params, "level"));
        reqVO.setAreaSize(ctx.optDecimal(params, "areaSize"));
        reqVO.setHouseType(ctx.optString(params, "houseType"));
        reqVO.setStage(ctx.optString(params, "stage"));
        reqVO.setOwnerId(ctx.optLong(params, "ownerId"));

        Long customerId = customerService.createCustomer(reqVO);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("customerId", customerId);
        data.put("name", reqVO.getName());
        data.put("phone", reqVO.getPhone());
        data.put("deptId", reqVO.getDeptId());

        String paramsText = "customer.create|name=" + reqVO.getName()
                + "|phone=" + reqVO.getPhone()
                + "|dept=" + reqVO.getDeptId()
                + "|project=" + reqVO.getProjectName();
        return AgentToolResult.ofWrite(data, customerId, paramsText);
    }
}
