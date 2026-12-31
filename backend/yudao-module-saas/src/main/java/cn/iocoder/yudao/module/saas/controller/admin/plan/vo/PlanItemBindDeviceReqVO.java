/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 点位绑定 / 解绑真实设备
 *
 * deviceId 传 null 表示解绑：这个点位退回「纯展示」，
 * 不再是「没传这个字段」—— 解绑本身是一个明确的动作，不能靠缺省值表达。
 */
@Schema(description = "管理后台 - 点位绑定真实设备 Request VO")
@Data
public class PlanItemBindDeviceReqVO {

    @Schema(description = "点位（明细）编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "点位编号不能为空")
    private Long itemId;

    @Schema(description = "设备编号；传 null 表示解绑", example = "1024")
    private Long deviceId;

}
