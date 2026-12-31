/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.linkage;

import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertEventDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectAcceptanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;

/**
 * 板块联动钩子：由业务主流程在关键节点调用，规则未启用时什么都不做
 *
 * <p>所有方法都保证「不抛异常」：联动是锦上添花，失败只记日志与最近触发结果，
 * 绝不能反过来让确认验收、告警扫描这些主流程失败。
 */
public interface LinkageService {

    /** 项目验收单确认通过后调用 */
    void onAcceptancePassed(ProjectAcceptanceDO acceptance, ProjectDO project);

    /** 告警事件落库后调用（只有「严重」级别的设备告警会继续往下走） */
    void onAlertEvent(AlertEventDO event);
}