/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertEventPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertRulePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertRuleSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertTestNotifyRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertEventDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertRuleDO;
import cn.iocoder.yudao.module.saas.service.iot.AlertNotifier;
import cn.iocoder.yudao.module.saas.service.iot.AlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - IoT 设备告警
 *
 * 规则可改可删；事件只读 —— 没有修改/删除事件的接口，
 * 那是「当时发生了什么」的凭据，删掉等于把事故现场一起删了。
 *
 * 直接返回 DO 而不是再建一套 RespVO：这两张表里没有需要脱敏的字段
 * （令牌在 iot_ha_instance，不在这里），多一层 BeanUtils 拷贝只是多一份要同步维护的字段清单。
 */
@Tag(name = "管理后台 - IoT 设备告警")
@RestController
@RequestMapping("/saas/iot/alert")
@Validated
public class AlertController {

    @Resource
    private AlertService alertService;

    // ==================== 规则 ====================

    @PostMapping("/rule/create")
    @Operation(summary = "创建告警规则")
    @PreAuthorize("@ss.hasPermission('saas:iot:alert:create')")
    public CommonResult<Long> createRule(@Valid @RequestBody AlertRuleSaveReqVO createReqVO) {
        return success(alertService.createRule(createReqVO));
    }

    @PutMapping("/rule/update")
    @Operation(summary = "修改告警规则")
    @PreAuthorize("@ss.hasPermission('saas:iot:alert:update')")
    public CommonResult<Boolean> updateRule(@Valid @RequestBody AlertRuleSaveReqVO updateReqVO) {
        alertService.updateRule(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/rule/delete")
    @Operation(summary = "删除告警规则", description = "逻辑删除；已产生的告警事件不受影响")
    @Parameter(name = "id", description = "规则编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:alert:delete')")
    public CommonResult<Boolean> deleteRule(@RequestParam("id") Long id) {
        alertService.deleteRule(id);
        return success(true);
    }

    @GetMapping("/rule/get")
    @Operation(summary = "获得告警规则详情")
    @Parameter(name = "id", description = "规则编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:iot:alert:query')")
    public CommonResult<AlertRuleDO> getRule(@RequestParam("id") Long id) {
        return success(alertService.getRule(id));
    }

    @GetMapping("/rule/page")
    @Operation(summary = "获得告警规则分页")
    @PreAuthorize("@ss.hasPermission('saas:iot:alert:query')")
    public CommonResult<PageResult<AlertRuleDO>> getRulePage(@Valid AlertRulePageReqVO pageReqVO) {
        return success(alertService.getRulePage(pageReqVO));
    }

    // ==================== 事件 ====================

    @GetMapping("/event/page")
    @Operation(summary = "获得告警事件分页", description = "按发生时间倒序；只读，不提供修改与删除")
    @PreAuthorize("@ss.hasPermission('saas:iot:alert:query')")
    public CommonResult<PageResult<AlertEventDO>> getEventPage(@Valid AlertEventPageReqVO pageReqVO) {
        return success(alertService.getEventPage(pageReqVO));
    }

    // ==================== 通知 ====================

    @PostMapping("/test-notify")
    @Operation(summary = "发送测试通知",
            description = "把一条测试消息发到配置的群机器人 Webhook；未配置 webhook 时返回 status=2")
    @PreAuthorize("@ss.hasPermission('saas:iot:alert:notify-test')")
    public CommonResult<AlertTestNotifyRespVO> testNotify() {
        AlertNotifier.NotifyResult result = alertService.sendTestNotify();
        AlertTestNotifyRespVO resp = new AlertTestNotifyRespVO();
        resp.setSuccess(result.isSent());
        resp.setStatus(result.getStatus());
        resp.setMessage(result.getError());
        return success(resp);
    }

}
