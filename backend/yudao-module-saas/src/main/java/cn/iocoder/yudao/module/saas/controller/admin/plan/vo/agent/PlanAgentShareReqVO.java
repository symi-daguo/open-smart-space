/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 生成客户分享链接（POST /saas/plan/agent/share）
 *
 * <p>直接复用 {@code PlanShareService#create}，这里只做「少字段、有默认值」的收口：
 * Agent 关心的是「给客户一条能看的链接」，不需要理解 mode / 撤销那一套。
 */
@Schema(description = "管理后台 - Agent 生成客户分享链接")
@Data
public class PlanAgentShareReqVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "方案编号不能为空")
    private Long planId;

    @Schema(description = "模式：1 演示（只播动画，默认）/ 2 验收（可下真机）", example = "1")
    @Min(value = 1, message = "模式只能是 1（演示）或 2（验收）")
    @Max(value = 2, message = "模式只能是 1（演示）或 2（验收）")
    private Integer mode = 1;

    /**
     * 是否允许分享页控制真机
     *
     * <p>默认 false：客户不是业主，在微信里误点「回家模式」把人家灯打开是事故。
     * 而且只有 mode=2（验收）才会真正生效，演示模式会被 PlanShareServiceImpl 强制关掉。
     */
    @Schema(description = "是否允许客户操作真机；仅 mode=2 生效", defaultValue = "false")
    private Boolean allowDevice = false;

    @Schema(description = "是否向客户展示报价", defaultValue = "true")
    private Boolean allowPrice = true;

    @Schema(description = "有效天数；0 / 空表示长期有效", example = "30")
    @Min(value = 0, message = "有效天数不能为负")
    @Max(value = 3650, message = "有效天数最多 3650 天")
    private Integer expireDays;

    @Schema(description = "备注，如「发给张先生看方案」")
    private String remark;
}
