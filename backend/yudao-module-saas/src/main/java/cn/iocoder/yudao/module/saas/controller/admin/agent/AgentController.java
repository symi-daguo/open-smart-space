/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentAccessOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentAuditPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentAuditRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyCreateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyVerifyReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentPolicyRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentPolicySaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolSaveReqVO;
import cn.iocoder.yudao.module.saas.service.agent.AgentAccessOverviewService;
import cn.iocoder.yudao.module.saas.service.agent.AgentKeyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.CREATE;
import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.DELETE;
import static cn.iocoder.yudao.framework.apilog.core.enums.OperateTypeEnum.UPDATE;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - Agent 授权
 *
 * 只有管理面：给机器人账号发 key、配工具白名单与策略、看审计。
 * 对外网关（拿着 sk-xxx 调工具）不在本轮范围，verify 也只在后台权限下开放，
 * 免得它变成一个公开的「这个 key 有效吗」探测接口。
 */
@Tag(name = "管理后台 - Agent 授权")
@RestController
@RequestMapping("/saas/agent")
@Validated
public class AgentController {

    @Resource
    private AgentKeyService agentKeyService;

    @Resource
    private AgentAccessOverviewService agentAccessOverviewService;

    // ==================== API Key ====================

    @PostMapping("/key/create")
    @ApiAccessLog(operateType = CREATE)
    @Operation(summary = "创建 API Key", description = "返回的明文 key 只出现这一次，之后任何接口都取不回")
    @PreAuthorize("@ss.hasPermission('saas:agent:key:create')")
    public CommonResult<AgentKeyCreateRespVO> createKey(@Valid @RequestBody AgentKeyCreateReqVO reqVO) {
        return success(agentKeyService.createKey(reqVO));
    }

    @GetMapping("/key/page")
    @Operation(summary = "获得 API Key 分页")
    @PreAuthorize("@ss.hasPermission('saas:agent:key:query')")
    public CommonResult<PageResult<AgentKeyRespVO>> getKeyPage(@Valid AgentKeyPageReqVO reqVO) {
        return success(agentKeyService.getKeyPage(reqVO));
    }

    @PutMapping("/key/update-status")
    @ApiAccessLog(operateType = UPDATE)
    @Operation(summary = "启用 / 停用 API Key")
    @PreAuthorize("@ss.hasPermission('saas:agent:key:update')")
    public CommonResult<Boolean> updateKeyStatus(@RequestParam("id") Long id,
                                                 @RequestParam("status") Integer status) {
        agentKeyService.updateKeyStatus(id, status);
        return success(true);
    }

    @DeleteMapping("/key/delete")
    @ApiAccessLog(operateType = DELETE)
    @Operation(summary = "删除 API Key")
    @PreAuthorize("@ss.hasPermission('saas:agent:key:delete')")
    public CommonResult<Boolean> deleteKey(@RequestParam("id") Long id) {
        agentKeyService.deleteKey(id);
        return success(true);
    }

    /**
     * 校验明文 key
     *
     * 返回 data = robotUserId，失败为 null（不告诉失败原因）。
     * 现在的消费者只有自检脚本；未来网关接进来时，把它挪到网关内部调用、
     * 或者干脆直接依赖 AgentKeyService 而不要经过 HTTP。
     *
     * **调用方 IP 从连接取，不从请求体取**：请求体里的 ip 是调用方自己填的，
     * 拿它判白名单等于白名单形同虚设（随手写 127.0.0.1 就过了）。
     * ServletUtils.getClientIP 已经处理了 X-Forwarded-For / X-Real-IP 两种反代头。
     */
    @PostMapping("/key/verify")
    @Operation(summary = "校验 API Key", description = "成功返回机器人账号编号，失败返回 null")
    @PreAuthorize("@ss.hasPermission('saas:agent:key:verify')")
    public CommonResult<Long> verifyKey(@Valid @RequestBody AgentKeyVerifyReqVO reqVO,
                                        HttpServletRequest request) {
        return success(agentKeyService.verifyKey(reqVO.getPlainKey(),
                ServletUtils.getClientIP(request)));
    }

    // ==================== 工具授权 ====================

    @GetMapping("/tool/list")
    @Operation(summary = "获得机器人的工具授权列表")
    @PreAuthorize("@ss.hasPermission('saas:agent:tool:query')")
    public CommonResult<List<AgentToolRespVO>> getToolList(@RequestParam("robotUserId") Long robotUserId) {
        return success(agentKeyService.getToolList(robotUserId));
    }

    @GetMapping("/tool/catalog")
    @Operation(summary = "获得可选工具清单", description = "内置常量，不落库")
    @PreAuthorize("@ss.hasPermission('saas:agent:tool:query')")
    public CommonResult<List<AgentToolCatalogRespVO>> getToolCatalog() {
        return success(agentKeyService.getToolCatalog());
    }

    @GetMapping("/tool/access-overview")
    @Operation(summary = "获得工具授权总览",
            description = "把站内助手白名单、API Key 工具授权、板块开关三层合并成一张只读表，用于核对谁能用哪些工具")
    @PreAuthorize("@ss.hasPermission('saas:agent:tool:query')")
    public CommonResult<AgentAccessOverviewRespVO> getToolAccessOverview() {
        return success(agentAccessOverviewService.getOverview());
    }

    @PutMapping("/tool/save")
    @Operation(summary = "保存工具授权", description = "整体覆盖：提交的就是保存后生效的全部工具")
    @PreAuthorize("@ss.hasPermission('saas:agent:tool:save')")
    public CommonResult<Boolean> saveTools(@Valid @RequestBody AgentToolSaveReqVO reqVO) {
        agentKeyService.saveTools(reqVO);
        return success(true);
    }

    // ==================== 调用策略 ====================

    @GetMapping("/policy/get")
    @Operation(summary = "获得调用策略", description = "没配过返回默认值，不报错")
    @PreAuthorize("@ss.hasPermission('saas:agent:policy:query')")
    public CommonResult<AgentPolicyRespVO> getPolicy(@RequestParam("robotUserId") Long robotUserId) {
        return success(agentKeyService.getPolicy(robotUserId));
    }

    @PutMapping("/policy/save")
    @Operation(summary = "保存调用策略")
    @PreAuthorize("@ss.hasPermission('saas:agent:policy:save')")
    public CommonResult<Long> savePolicy(@Valid @RequestBody AgentPolicySaveReqVO reqVO) {
        return success(agentKeyService.savePolicy(reqVO));
    }

    // ==================== 审计日志（只读） ====================

    @GetMapping("/audit/page")
    @Operation(summary = "获得审计日志分页", description = "只读；每次 Key 校验由服务端写一条")
    @PreAuthorize("@ss.hasPermission('saas:agent:audit:query')")
    public CommonResult<PageResult<AgentAuditRespVO>> getAuditPage(@Valid AgentAuditPageReqVO reqVO) {
        return success(agentKeyService.getAuditPage(reqVO));
    }

}
