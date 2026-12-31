/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertEventPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertRulePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.AlertRuleSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertEventDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertRuleDO;

/**
 * 设备告警 Service
 *
 * 规则是配置（可改可删），事件是日志（只增不改不删）。
 * 检测入口只有一个 {@link #evaluate()}，由 AlertScanTask 每 60 秒按租户调一次；
 * 手工触发检测也调它，不另写一套判断逻辑。
 */
public interface AlertService {

    // ==================== 规则 ====================

    Long createRule(AlertRuleSaveReqVO createReqVO);

    void updateRule(AlertRuleSaveReqVO updateReqVO);

    /** 删除规则（逻辑删除）。已产生的告警事件不受影响：事件里冗余了规则名 */
    void deleteRule(Long id);

    /** 获得规则，不存在时抛业务异常 */
    AlertRuleDO getRule(Long id);

    PageResult<AlertRuleDO> getRulePage(AlertRulePageReqVO pageReqVO);

    // ==================== 事件 ====================

    PageResult<AlertEventDO> getEventPage(AlertEventPageReqVO pageReqVO);

    // ==================== 检测 ====================

    /**
     * 在当前租户内跑一轮检测
     *
     * 前置条件：调用方已经设置好租户上下文（定时任务用 TenantUtils.execute，
     * 手工接口由 web 层的租户过滤器负责）。本方法不自己切租户。
     *
     * 行为：实例离线 → 探活；设备离线 / 数值阈值 → 按实例拉一次全量 states 再判断。
     * 同一规则同一对象 10 分钟内只落一条事件。
     */
    void evaluate();

    /**
     * 发一条测试通知（不落事件），用来验证 webhook 通不通
     *
     * @return 发送结果；status 与 iot_alert_event.notify_status 同一套取值
     */
    AlertNotifier.NotifyResult sendTestNotify();

}
