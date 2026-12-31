/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.iot.SceneService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * scene.query —— 查询场景列表（只读，低风险）。
 *
 * <p>为什么需要：`scene.dispatch` 要 `sceneId`，但场景 id 用户不会记、
 * 模型也不可能凭空知道。没有这个工具时，「执行回家场景」这类指令
 * 模型只能反复查客户/项目/设备，最后一句话「还没形成最终结论」。
 *
 * <p>返回里**不带 definition（动作定义）和 variables（变量）** ——
 * 那是可能几百行的 jsonb，塞进模型上下文既费 token 又容易让模型
 * 误以为是它要执行的参数。模型只需要「场景叫什么、编号多少」。
 */
@Component
public class SceneQueryTool implements AgentToolHandler {

    @Resource
    private SceneService sceneService;

    @Override
    public String toolName() {
        return "scene.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        ScenePageReqVO reqVO = new ScenePageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        // pageSize 是分页大小，按 schema 向模型声明的上限 50 钳位，不能当批量提交条数校验
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setName(ctx.optString(params, "name"));
        reqVO.setCategory(ctx.optString(params, "category"));
        reqVO.setStatus(ctx.optInt(params, "status"));

        PageResult<SceneDO> page = sceneService.getScenePage(reqVO);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (SceneDO scene : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("sceneId", scene.getId());
            row.put("name", scene.getName());
            row.put("category", scene.getCategory());
            row.put("description", scene.getDescription());
            row.put("status", scene.getStatus());
            row.put("lastFireTime", scene.getLastFireTime());
            row.put("cooldownSeconds", scene.getCooldownSeconds());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);

        String paramsText = "scene.query|name=" + reqVO.getName()
                + "|category=" + reqVO.getCategory()
                + "|status=" + reqVO.getStatus();
        return AgentToolResult.ofQuery(data, paramsText);
    }
}
