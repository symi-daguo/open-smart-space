/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanFloorplanDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanFloorplanMapper;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.plan.PlanService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * plan.floorplan.query —— 查询方案下的户型图（只读，低风险）。
 *
 * <p>为什么需要：`plan.floorplan.style` 要 `floorplanId`，而户型图 id
 * 是 `plan_floorplan` 表的主键——用户记不住、模型更猜不到。
 * 补上这个工具，模型才能「先查方案 → 再查户型图 → 再改风格」走完整条链。
 *
 * <p>为什么直接注入 Mapper 而不扩 Service 接口：`selectListByPlanId` 是纯列表读、
 * 无业务规则（设计器的聚合读在 PlanDesignerService 里已经做完了），
 * 为一个只读列表再加一对 Service 接口方法只会让分层变簿。
 *
 * <p>只返回 id 和名字：图片 URL / 尺寸 / 裁剪框对「改成什么风格」这个决策没用，
 * 带进上下文只能烧 token。
 */
@Component
public class PlanFloorplanQueryTool implements AgentToolHandler {

    @Resource
    private PlanService planService;

    @Resource
    private PlanFloorplanMapper planFloorplanMapper;

    @Override
    public String toolName() {
        return "plan.floorplan.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        PlanPageReqVO reqVO = new PlanPageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        // pageSize 是分页大小，按 schema 向模型声明的上限 50 钳位，不能当批量提交条数校验
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setName(ctx.optString(params, "planName"));
        reqVO.setProjectName(ctx.optString(params, "projectName"));
        reqVO.setPlanNo(ctx.optString(params, "planNo"));
        reqVO.setCustomerId(ctx.optLong(params, "customerId"));

        // 支持直接给 planId 精确定位，省掉一次「按名字猜」的往返
        Long planId = ctx.optLong(params, "planId");

        List<Map<String, Object>> list = new ArrayList<>();
        int plansScanned = 0;
        if (planId != null) {
            appendFloorplans(planId, null, list);
            plansScanned = 1;
        } else {
            PageResult<PlanDO> page = planService.getPlanPage(reqVO);
            for (PlanDO plan : page.getList()) {
                appendFloorplans(plan.getId(), plan.getName(), list);
                plansScanned++;
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("plansScanned", plansScanned);
        data.put("total", list.size());
        data.put("list", list);

        String paramsText = "plan.floorplan.query|planId=" + planId
                + "|planName=" + reqVO.getName()
                + "|projectName=" + reqVO.getProjectName();
        return AgentToolResult.ofQuery(data, paramsText);
    }

    private void appendFloorplans(Long planId, String planName, List<Map<String, Object>> list) {
        List<PlanFloorplanDO> floorplans = planFloorplanMapper.selectListByPlanId(planId);
        for (PlanFloorplanDO fp : floorplans) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("floorplanId", fp.getId());
            row.put("planId", planId);
            row.put("planName", planName);
            row.put("name", fp.getName());
            row.put("floorIndex", fp.getFloorIndex());
            list.add(row);
        }
    }
}
