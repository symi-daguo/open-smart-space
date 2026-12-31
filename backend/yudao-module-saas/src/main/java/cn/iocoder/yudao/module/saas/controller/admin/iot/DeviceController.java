/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceBindReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DevicePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceSimpleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceStatisticsRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceSyncRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceUpdateReqVO;
import cn.iocoder.yudao.module.saas.service.iot.DeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 设备实体")
@RestController
@RequestMapping("/saas/iot/device")
@Validated
public class DeviceController {

    @Resource
    private DeviceService deviceService;

    @PostMapping("/control")
    @Operation(summary = "控制设备",
            description = "对应 HA 的 services 调用。服务名走白名单（灯/开关/窗帘/空调/门锁/扫地机/影音），传感器只读不可控。"
                    + "执行成功后会回读一次状态，让卡片立刻显示最新值")
    @PreAuthorize("@ss.hasPermission('saas:iot:device:control')")
    public CommonResult<DeviceControlRespVO> controlDevice(@Valid @RequestBody DeviceControlReqVO reqVO) {
        return success(deviceService.controlDevice(reqVO));
    }

    @PostMapping("/sync")
    @Operation(summary = "同步设备", description = "从 HA 的 /api/states 拉全部实体，按 (实例, 实体) upsert 到本地影子表")
    @Parameter(name = "instanceId", description = "HA 实例编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:device:sync')")
    public CommonResult<DeviceSyncRespVO> syncDevices(@RequestParam("instanceId") Long instanceId) {
        return success(deviceService.syncDevices(instanceId));
    }

    @GetMapping("/page")
    @Operation(summary = "获得设备分页")
    @PreAuthorize("@ss.hasPermission('saas:iot:device:query')")
    public CommonResult<PageResult<DeviceRespVO>> getDevicePage(@Valid DevicePageReqVO pageReqVO) {
        return success(deviceService.getDevicePage(pageReqVO));
    }

    @GetMapping("/get")
    @Operation(summary = "获得设备详情")
    @Parameter(name = "id", description = "设备编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:device:query')")
    public CommonResult<DeviceRespVO> getDevice(@RequestParam("id") Long id) {
        return success(deviceService.getDevice(id));
    }

    @PutMapping("/update")
    @Operation(summary = "修改设备",
            description = "只允许改显示名/关联产品/关联项目/房间/备注；实体 ID、实例、状态由 HA 决定，不接受前端修改")
    @PreAuthorize("@ss.hasPermission('saas:iot:device:update')")
    public CommonResult<Boolean> updateDevice(@Valid @RequestBody DeviceUpdateReqVO updateReqVO) {
        deviceService.updateDevice(updateReqVO);
        return success(true);
    }

    @PostMapping("/refresh-state")
    @Operation(summary = "刷新单个设备状态",
            description = "回源到 HA 拉这一个实体的最新状态。列表页的 state 是快照，需要实时值时必须先调这个")
    @Parameter(name = "instanceId", description = "HA 实例编号", required = true)
    @Parameter(name = "entityId", description = "HA 实体 ID，如 light.ke_ting_zhu_deng", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:device:refresh')")
    public CommonResult<Boolean> refreshState(@RequestParam("instanceId") Long instanceId,
                                             @RequestParam("entityId") String entityId) {
        deviceService.refreshState(instanceId, entityId);
        return success(true);
    }

    @PutMapping("/batch-bind")
    @Operation(summary = "批量关联设备到项目房间")
    @PreAuthorize("@ss.hasPermission('saas:iot:device:bind')")
    public CommonResult<Boolean> batchBind(@Valid @RequestBody DeviceBindReqVO bindReqVO) {
        deviceService.batchBind(bindReqVO);
        return success(true);
    }

    @GetMapping("/list-all-simple")
    @Operation(summary = "获得设备下拉选项", description = "给告警规则等选择器用；不带 keyword 时返回前 50 条，limit 上限 200")
    @PreAuthorize("@ss.hasPermission('saas:iot:device:query')")
    public CommonResult<java.util.List<DeviceSimpleRespVO>> getSimpleList(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "limit", required = false) Integer limit) {
        return success(deviceService.getSimpleList(keyword, limit));
    }

    @GetMapping("/statistics")
    @Operation(summary = "获得设备统计", description = "按域分组计数 + 已关联/未关联产品数")
    @PreAuthorize("@ss.hasPermission('saas:iot:device:statistics')")
    public CommonResult<DeviceStatisticsRespVO> getStatistics() {
        return success(deviceService.getStatistics());
    }
}
