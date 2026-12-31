/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpPortUsageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerSaveReqVO;
import cn.iocoder.yudao.module.saas.service.iot.FrpService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - frp 组网
 *
 * 和实例模块那个旧的 POST /saas/iot/instance/{id}/frp-config 的关系：
 *   那个是「一次性文本生成器」（用户自己填服务端和端口，什么都不落库），保留不动；
 *   这里是「组网管理」（服务端、端口池、隧道状态、access_url 回填）。
 *   两套并存不冲突：临时试一下用旧的，正式给客户部署用这套。
 *
 * 返回体不带 DO：FrpServerDO 里有明文 auth_token，直接序列化出去就是泄露。
 */
@Tag(name = "管理后台 - frp 组网")
@RestController
@RequestMapping("/saas/iot/frp")
@Validated
public class FrpController {

    @Resource
    private FrpService frpService;

    // ==================== 服务端管理 ====================

    @GetMapping("/server/page")
    @Operation(summary = "获得 frp 服务端分页")
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:query')")
    public CommonResult<PageResult<FrpServerRespVO>> getServerPage(@Valid FrpServerPageReqVO pageReqVO) {
        return success(frpService.getFrpServerPage(pageReqVO));
    }

    @GetMapping("/server/list")
    @Operation(summary = "获得 frp 服务端全量列表", description = "供下拉选择使用")
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:query')")
    public CommonResult<List<FrpServerRespVO>> getServerList() {
        return success(frpService.getFrpServerList());
    }

    @GetMapping("/server/get")
    @Operation(summary = "获得 frp 服务端")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:query')")
    public CommonResult<FrpServerRespVO> getServer(@RequestParam("id") Long id) {
        return success(frpService.getFrpServer(id));
    }

    @PostMapping("/server/create")
    @Operation(summary = "创建 frp 服务端")
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:create')")
    public CommonResult<Long> createServer(@Valid @RequestBody FrpServerSaveReqVO createReqVO) {
        return success(frpService.createFrpServer(createReqVO));
    }

    @PutMapping("/server/update")
    @Operation(summary = "修改 frp 服务端", description = "authToken 留空表示不修改")
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:update')")
    public CommonResult<Boolean> updateServer(@Valid @RequestBody FrpServerSaveReqVO updateReqVO) {
        frpService.updateFrpServer(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/server/delete")
    @Operation(summary = "删除 frp 服务端", description = "还有实例在这台服务端上启用着隧道时不允许删除")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:delete')")
    public CommonResult<Boolean> deleteServer(@RequestParam("id") Long id) {
        frpService.deleteFrpServer(id);
        return success(true);
    }

    @GetMapping("/server/port-usage")
    @Operation(summary = "获得端口池使用情况", description = "已用端口数 / 总端口数 / 使用率 / 已用端口列表")
    @Parameter(name = "serverId", description = "服务端编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:query')")
    public CommonResult<FrpPortUsageRespVO> getPortUsage(@RequestParam("serverId") Long serverId) {
        return success(frpService.getPortUsage(serverId));
    }

    // ==================== 实例隧道 ====================

    @PostMapping("/enable")
    @Operation(summary = "启用隧道",
            description = "分配远程端口并回填 access_url，返回生成的客户端配置（TOML）")
    @Parameter(name = "instanceId", description = "HA 实例编号", required = true)
    @Parameter(name = "serverId", description = "frp 服务端编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:enable')")
    public CommonResult<FrpConfigRespVO> enable(@RequestParam("instanceId") Long instanceId,
                                                @RequestParam("serverId") Long serverId) {
        return success(frpService.enableFrp(instanceId, serverId));
    }

    @PostMapping("/disable")
    @Operation(summary = "停用隧道", description = "释放远程端口，access_url 退回内网地址")
    @Parameter(name = "instanceId", description = "HA 实例编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:disable')")
    public CommonResult<Boolean> disable(@RequestParam("instanceId") Long instanceId) {
        frpService.disableFrp(instanceId);
        return success(true);
    }

    @GetMapping("/config")
    @Operation(summary = "查看客户端配置",
            description = "纯生成不落库。content 含明文 auth.token，接口本身不记录该字段的日志")
    @Parameter(name = "instanceId", description = "HA 实例编号", required = true)
    @Parameter(name = "format", description = "toml（frp 0.52+）或 ini（0.51 及以前）")
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:config')")
    public CommonResult<FrpConfigRespVO> getConfig(@RequestParam("instanceId") Long instanceId,
                                                    @RequestParam(value = "format", required = false) String format) {
        return success(frpService.getConfig(instanceId, format));
    }

    @PostMapping("/{instanceId}/refresh-status")
    @Operation(summary = "刷新隧道状态",
            description = "探活 access_url 的 /api/：有 HTTP 响应即视为隧道连通（401 也算，因为没带令牌）")
    @Parameter(name = "instanceId", description = "HA 实例编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:refresh')")
    public CommonResult<FrpOverviewRespVO.Tunnel> refreshStatus(@PathVariable("instanceId") Long instanceId) {
        return success(frpService.refreshStatus(instanceId));
    }

    @GetMapping("/overview")
    @Operation(summary = "获得组网总览", description = "走 frp 的实例按状态分组统计 + 逐条隧道明细")
    @PreAuthorize("@ss.hasPermission('saas:iot:frp:query')")
    public CommonResult<FrpOverviewRespVO> getOverview() {
        return success(frpService.getOverview());
    }

}
