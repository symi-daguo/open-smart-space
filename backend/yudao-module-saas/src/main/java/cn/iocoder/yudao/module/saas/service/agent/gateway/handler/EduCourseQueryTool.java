/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway.handler;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo.EduCoursePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduCourseDO;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentCallContext;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolHandler;
import cn.iocoder.yudao.module.saas.service.agent.gateway.AgentToolResult;
import cn.iocoder.yudao.module.saas.service.edu.course.EduCourseService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * edu.course.query —— 查询课程（只读，低风险）
 *
 * <p>教务板块原来只有签到抽奖、核销、评分三类工具，缺「课程」这个最基础的查询；
 * 客户问「有哪些进阶课」时模型只能查活动，答非所问。
 */
@Component
public class EduCourseQueryTool implements AgentToolHandler {

    @Resource
    private EduCourseService courseService;

    @Override
    public String toolName() {
        return "edu.course.query";
    }

    @Override
    public AgentToolResult execute(Map<String, Object> params, AgentCallContext ctx) {
        EduCoursePageReqVO reqVO = new EduCoursePageReqVO();
        reqVO.setPageNo(ctx.pageNo(params));
        reqVO.setPageSize(Math.max(1, Math.min(ctx.pageSize(params), 50)));
        reqVO.setName(ctx.optString(params, "name"));
        reqVO.setCategory(ctx.optString(params, "category"));
        reqVO.setLevel(ctx.optInt(params, "level"));
        reqVO.setStatus(ctx.optInt(params, "status"));

        PageResult<EduCourseDO> page = courseService.getCoursePage(reqVO);
        List<Map<String, Object>> list = new ArrayList<>(page.getList().size());
        for (EduCourseDO course : page.getList()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("courseId", course.getId());
            row.put("code", course.getCode());
            row.put("name", course.getName());
            row.put("category", course.getCategory());
            row.put("level", course.getLevel());
            row.put("durationHours", course.getDurationHours());
            row.put("price", course.getPrice());
            row.put("status", course.getStatus());
            list.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNo", reqVO.getPageNo());
        data.put("pageSize", reqVO.getPageSize());
        data.put("list", list);

        String paramsText = "edu.course.query|name=" + reqVO.getName()
                + "|category=" + reqVO.getCategory()
                + "|level=" + reqVO.getLevel()
                + "|status=" + reqVO.getStatus();
        return AgentToolResult.ofQuery(data, paramsText);
    }

}