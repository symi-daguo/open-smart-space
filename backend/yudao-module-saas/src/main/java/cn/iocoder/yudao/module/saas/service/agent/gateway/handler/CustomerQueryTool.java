/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.customer.CustomerService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * customer.query —— 查询客户基础资料（只读，低风险）。
 *
 * <p>只返回跟进调度需要的字段，**不返回 remark / demand 这类自由文本**——
 * 那里面常写客户隐私（门禁密码、宠物、家里没人的时间段），
 * 机器人按客户名+电话已经足够定位，没必要把备注整段读走。
 */
@Component
public class CustomerQueryTool implements AgentToolHandler {

    @Resource
    private CustomerService customerService;

    @Override
    public String toolName() {
        return "customer.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        CustomerPageReqVO reqVO = new CustomerPageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        // pageSize 是分页大小，按 schema 向模型声明的上限 50 钳位，不能当批量提交条数校验
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setName(ctx.optString(params, "name"));
        reqVO.setPhone(ctx.optString(params, "phone"));
        reqVO.setProjectName(ctx.optString(params, "projectName"));
        reqVO.setStatus(ctx.optInt(params, "status"));
        reqVO.setLevel(ctx.optInt(params, "level"));
        reqVO.setStage(ctx.optString(params, "stage"));
        reqVO.setHouseType(ctx.optString(params, "houseType"));
        reqVO.setOwnerId(ctx.optLong(params, "ownerId"));
        reqVO.setDeptId(ctx.optLong(params, "deptId"));

        PageResult<CustomerDO> page = customerService.getCustomerPage(reqVO);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (CustomerDO c : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("customerId", c.getId());
            row.put("name", c.getName());
            row.put("companyName", c.getCompanyName());
            row.put("projectName", c.getProjectName());
            row.put("phone", c.getPhone());
            row.put("status", c.getStatus());
            row.put("level", c.getLevel());
            row.put("areaSize", c.getAreaSize());
            row.put("houseType", c.getHouseType());
            row.put("stage", c.getStage());
            row.put("ownerId", c.getOwnerId());
            row.put("deptId", c.getDeptId());
            row.put("nextFollowTime", c.getNextFollowTime());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);

        String paramsText = "customer.query|name=" + reqVO.getName()
                + "|phone=" + reqVO.getPhone()
                + "|status=" + reqVO.getStatus()
                + "|stage=" + reqVO.getStage()
                + "|owner=" + reqVO.getOwnerId();
        return AgentToolResult.ofQuery(data, paramsText);
    }
}
