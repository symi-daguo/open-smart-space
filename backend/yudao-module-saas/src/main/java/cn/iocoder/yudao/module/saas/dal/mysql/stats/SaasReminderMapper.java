/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stats;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;

/**
 * 业务提醒扫描的辅助查询
 *
 * 只做一件现有 Mapper 没覆盖的事：判断「今天是否已经发过提醒」，用于去重。
 * system_notify_message 是上游 system 模块的表，saas 模块里没有它的 DO，
 * 所以这里手写 SQL——**必须自己带 user_id 条件**，不能指望租户拦截器（它会因为没 DO 而跳过）。
 */
@Mapper
public interface SaasReminderMapper {

    /**
     * 今天是否已经给这个用户发过同一模板的提醒
     *
     * @param since 今天 00:00
     */
    @Select("""
            SELECT count(1)
              FROM system_notify_message
             WHERE deleted = 0
               AND user_id = #{userId}
               AND template_code = #{templateCode}
               AND create_time >= #{since}
            """)
    int countSentSince(@Param("userId") Long userId,
                       @Param("templateCode") String templateCode,
                       @Param("since") LocalDateTime since);
}
