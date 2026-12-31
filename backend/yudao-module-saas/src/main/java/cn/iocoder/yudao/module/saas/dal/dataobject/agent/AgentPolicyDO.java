/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.agent;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Agent 调用策略 DO
 *
 * 一行 = 一个机器人账号的运行约束。字段含义见 docs/stages/M7-Agent授权.md。
 * 本轮只做「存」，不做「执行」：限流与配额要等网关接进来才有执法者。
 *
 * time_window 故意用 VARCHAR 而不是两个 TIME 列：先让管理员写成 "09:00-18:00" 这种
 * 人看得懂的串，等真有网关再决定要不要拆成结构化字段 —— 现在拆就是凭空猜格式。
 */
@TableName("agent_policy")
@Data
@EqualsAndHashCode(callSuper = true)
public class AgentPolicyDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "机器人账号编号")
    private Long robotUserId;

    @Schema(description = "允许调用的时间窗，如 09:00-18:00；为空表示不限")
    private String timeWindow;

    @Schema(description = "单次调用最多处理多少条数据")
    private Integer maxBatchSize;

    @Schema(description = "每日调用配额")
    private Integer dailyQuota;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

}
