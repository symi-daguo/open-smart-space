/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneTriggerCheckRespVO;

/**
 * 场景自动触发 Service
 *
 * 职责边界：
 *   - 判断「条件成不成立」在这里（阈值、持续时长、冷却）；
 *   - 「下发」不在这个类里 —— 一律调 DispatchService，复用它的记录先落库、
 *     60 秒串行预算、逐条结果回填。自己写一套下发就等着审计记录对不上。
 *
 * 与 SceneService 的关系：
 *   触发条件只是场景上的一个字段，保存/校验在 SceneService；这里只读场景、算条件、发命令。
 *   所以这里绝不修改场景的 definition，只写 last_fire_time 一列（抢占用）。
 */
public interface SceneTriggerService {

    /**
     * 定时任务入口：逐个租户扫一遍「已发布 且 有触发条件」的场景
     *
     * 每台 HA 实例只拉一次 states（按实例分组），单台实例失败不影响其它实例，
     * 任何异常都只记日志，不向外抛 —— 抛出去会让整轮任务中断，下一轮还得重来。
     */
    void scanAllTenants();

    /**
     * 立即判断一个场景（供手动自检接口使用）
     *
     * @param sceneId 场景编号
     * @param fire    条件成立且不在冷却中时，是否真的下发
     *                （true = 走与人手动下发完全相同的路径，含实例授权校验）
     * @return 判断结果；无论成不成立都返回，不抛「条件不满足」这类异常
     */
    SceneTriggerCheckRespVO check(Long sceneId, boolean fire);

}
