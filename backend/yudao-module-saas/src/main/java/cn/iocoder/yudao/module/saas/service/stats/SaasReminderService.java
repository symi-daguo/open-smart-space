/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import java.util.Map;

/**
 * 业务待办提醒
 *
 * 站内信通道与顶栏铃铛是上游现成的（`/system/notify-message/*`），
 * 但**没有任何业务事件去发消息** —— 铃铛永远是 0。这个服务补的就是那段：
 * 把「今天该干什么 + 已经拖过期的」汇成一条站内信发给当前登录人。
 *
 * 为什么发汇总一条而不是每条一个：
 *   一天几条消息没人看，反而把真正重要的消息淹了；汇总一条每天一次，点进去看工作台即可。
 *   去重也好做：同一模板、同一用户、同一天只发一条。
 */
public interface SaasReminderService {

    /**
     * 扫描并发送今日提醒
     *
     * @param userId 接收人（后台用户 id）
     * @param force  为 true 时忽略「今天已发过」的去重，用于手动验证
     * @return 结果：是否发送、跳过原因、汇总文案
     */
    Map<String, Object> scanAndSend(Long userId, boolean force);
}
