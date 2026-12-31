/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 工具授权整体覆盖式保存
 *
 * 为什么是「整体覆盖」而不是逐条增删：
 * 前端就是一个工具清单的开关面板，用户点完保存，意图是「现在生效的就是这一屏」。
 * 逐条接口会让「取消勾选」变成一个额外的删除请求，少发一次就留下了一个多余的授权。
 */
@Schema(description = "管理后台 - Agent 工具授权保存 Request VO")
@Data
public class AgentToolSaveReqVO {

    @Schema(description = "机器人账号编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "机器人账号不能为空")
    private Long robotUserId;

    @Schema(description = "工具清单（全量）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "至少要提交一个工具，全部禁用请提交 enabled=false 的行")
    @Valid
    private List<Item> tools;

    @Data
    public static class Item {

        @Schema(description = "工具名", requiredMode = Schema.RequiredMode.REQUIRED, example = "device.control")
        @NotEmpty(message = "工具名不能为空")
        private String toolName;

        @Schema(description = "是否允许调用", example = "true")
        private Boolean enabled;

        @Schema(description = "调用前是否需要人工确认", example = "true")
        private Boolean needConfirm;

    }

}
