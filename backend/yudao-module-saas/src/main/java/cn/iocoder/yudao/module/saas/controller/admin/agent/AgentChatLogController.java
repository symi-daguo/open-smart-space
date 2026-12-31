/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatCalendarItemVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatMessageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentChatSessionRespVO;
import cn.iocoder.yudao.module.saas.service.agent.chat.AgentChatSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 对话日志（经营助手 / 知识库问答的历史）
 *
 * 和 {@link AgentChatController} 共用 /saas/agent/chat 前缀：
 *   那边是「发问」（POST /，/status，/tool/execute），
 *   这边是「翻历史」（/session/page、/session/messages、/calendar、/session/delete）。
 *   合在一个 Controller 里会让对话主流程和日志查询互相牵连，分开更好读。
 *
 * 数据边界：所有接口只返回当前登录用户自己的会话，
 * userId 由后端从登录态取，**不接受前端传参**。
 */
@Tag(name = "管理后台 - 对话日志")
@RestController
@RequestMapping("/saas/agent/chat")
public class AgentChatLogController {

    @Resource
    private AgentChatSessionService agentChatSessionService;

    @GetMapping("/session/page")
    @Operation(summary = "获得我的会话分页", description = "按最后活跃时间倒序；date 只取最后活跃在这天的会话")
    @PreAuthorize("@ss.hasPermission('saas:agent:chat:query')")
    public CommonResult<PageResult<AgentChatSessionRespVO>> getSessionPage(
            @RequestParam(value = "pageNo", required = false, defaultValue = "1") Integer pageNo,
            @RequestParam(value = "pageSize", required = false, defaultValue = "10") Integer pageSize,
            @Parameter(description = "来源：1=经营助手 2=知识问答，不传则全部")
            @RequestParam(value = "source", required = false) Integer source,
            @Parameter(description = "只取最后活跃在这天的会话")
            @RequestParam(value = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "只取归档到该客户的会话")
            @RequestParam(value = "customerId", required = false) Long customerId,
            @Parameter(description = "只取归档到该项目的会话")
            @RequestParam(value = "projectId", required = false) Long projectId) {
        PageParam pageParam = new PageParam();
        pageParam.setPageNo(pageNo == null || pageNo < 1 ? 1 : pageNo);
        pageParam.setPageSize(pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 200));
        return success(agentChatSessionService.page(source, date, customerId, projectId, pageParam));
    }

    @GetMapping("/session/messages")
    @Operation(summary = "获得会话内的消息", description = "按时间正序；会话不属于当前用户时返回「对话记录不存在」")
    @Parameter(name = "sessionId", description = "会话编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:agent:chat:query')")
    public CommonResult<List<AgentChatMessageRespVO>> getMessages(@RequestParam("sessionId") Long sessionId) {
        return success(agentChatSessionService.listMessages(sessionId));
    }

    @GetMapping("/calendar")
    @Operation(summary = "聊天日历", description = "返回本月每天提问数；month 形如 yyyy-MM，不传取当月")
    @Parameter(name = "month", description = "月份，格式 YYYY-MM", example = "yyyy-MM")
    @PreAuthorize("@ss.hasPermission('saas:agent:chat:query')")
    public CommonResult<List<AgentChatCalendarItemVO>> getCalendar(
            @RequestParam(value = "month", required = false) String month) {
        return success(agentChatSessionService.calendar(month));
    }

    @DeleteMapping("/session/delete")
    @Operation(summary = "删除会话", description = "逻辑删除会话及其消息")
    @Parameter(name = "id", description = "会话编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:agent:chat:delete')")
    public CommonResult<Boolean> deleteSession(@RequestParam("id") Long id) {
        agentChatSessionService.deleteSession(id);
        return success(true);
    }

}
