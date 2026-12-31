/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.linkage;

import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertEventDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectAcceptanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 板块联动钩子实现
 *
 * <p>执行顺序固定：判断规则是否生效 → 取配置 → 调 {@link LinkageTicketCreator}（独立新事务）建单
 * → 记录触发结果。任何一步失败都在这里被吃掉，只记 warn 日志 + 最近触发结果。
 */
@Service
@Slf4j
public class LinkageServiceImpl implements LinkageService {

    /** 告警级别：3 严重（与前端 ALERT_LEVEL 的 1 提醒 / 2 警告 / 3 严重一致） */
    private static final int ALERT_LEVEL_CRITICAL = 3;

    @Resource
    private LinkageRuleService ruleService;
    @Resource
    private LinkageTicketCreator ticketCreator;
    @Resource
    private DeviceMapper deviceMapper;
    @Resource
    private ProjectMapper projectMapper;

    @Override
    public void onAcceptancePassed(ProjectAcceptanceDO acceptance, ProjectDO project) {
        String code = LinkageRuleRegistry.RULE_ACCEPTANCE_FOLLOWUP;
        if (acceptance == null || project == null || project.getCustomerId() == null) {
            return;
        }
        try {
            if (!ruleService.isEnabled(code)) {
                return;
            }
            Long typeId = ruleService.getTypeId(code);
            if (typeId == null) {
                safeRecord(code, "未配置售后类型，已跳过", null, false);
                return;
            }
            String ticketNo = ticketCreator.createAcceptanceFollowupTicket(acceptance, project, typeId);
            safeRecord(code, "已生成回访工单 " + ticketNo, ticketNo, true);
            log.info("[onAcceptancePassed][联动生成回访工单 {}] 验收单={} 项目={}",
                    ticketNo, acceptance.getAcceptanceNo(), project.getProjectNo());
        } catch (Exception e) {
            log.warn("[onAcceptancePassed][联动失败] 验收单={} 项目={} 原因={}",
                    acceptance.getAcceptanceNo(), project.getId(), e.getMessage(), e);
            safeRecord(code, "失败：" + e.getMessage(), null, false);
        }
    }

    @Override
    public void onAlertEvent(AlertEventDO event) {
        String code = LinkageRuleRegistry.RULE_ALERT_AFTERSALE;
        if (event == null || !Integer.valueOf(AlertEventDO.OBJECT_TYPE_DEVICE).equals(event.getObjectType())) {
            return;
        }
        if (event.getLevel() == null || event.getLevel() < ALERT_LEVEL_CRITICAL) {
            return;
        }
        try {
            if (!ruleService.isEnabled(code)) {
                return;
            }
            Long typeId = ruleService.getTypeId(code);
            if (typeId == null) {
                safeRecord(code, "未配置售后类型，已跳过", null, false);
                return;
            }
            DeviceDO device = event.getObjectId() == null ? null : deviceMapper.selectById(event.getObjectId());
            if (device == null || device.getProjectId() == null) {
                // 设备没挂项目就找不到客户，建不了工单：属于正常情况，不记失败
                log.debug("[onAlertEvent][设备({}) 未关联项目，跳过联动]", event.getObjectId());
                return;
            }
            ProjectDO project = projectMapper.selectById(device.getProjectId());
            if (project == null || project.getCustomerId() == null) {
                log.debug("[onAlertEvent][项目({}) 不存在或未关联客户，跳过联动]", device.getProjectId());
                return;
            }
            String ticketNo = ticketCreator.createAlertTicket(event, device, project, typeId);
            safeRecord(code, "已生成售后工单 " + ticketNo, ticketNo, true);
            log.info("[onAlertEvent][联动生成售后工单 {}] 告警={} 设备={}",
                    ticketNo, event.getRuleName(), device.getFriendlyName());
        } catch (Exception e) {
            log.warn("[onAlertEvent][联动失败] 告警事件={} 原因={}", event.getId(), e.getMessage(), e);
            safeRecord(code, "失败：" + e.getMessage(), null, false);
        }
    }

    /** 记录触发结果本身也不能抛异常：主流程不因统计失败而失败 */
    private void safeRecord(String code, String result, String ref, boolean success) {
        try {
            ruleService.recordTrigger(code, result, ref, success);
        } catch (Exception e) {
            log.warn("[safeRecord][记录联动触发结果失败] rule={} result={}", code, result, e);
        }
    }
}