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
 * Agent 工具授权 DO
 *
 * 一行 = 「某个机器人账号」被允许调用「某个工具」。
 * 粒度是业务语义（device.control / scene.dispatch），不是权限点：
 * 机器人不登录后台，拿不到 system_role 那套 RBAC，只能单独给它一份清单。
 *
 * need_confirm 本轮只存不用：值来自工具清单里对高风险动作的建议，
 * 未来网关读到 true 时应当先落 agent_approval_task 等人工确认，再执行。
 */
@TableName("agent_tool")
@Data
@EqualsAndHashCode(callSuper = true)
public class AgentToolDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "机器人账号编号")
    private Long robotUserId;

    @Schema(description = "工具名，如 device.control")
    private String toolName;

    @Schema(description = "是否允许调用")
    private Boolean enabled;

    @Schema(description = "调用前是否要先人工确认（高风险动作）")
    private Boolean needConfirm;

}
