/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

/**
 * 点位设备控制
 *
 * <b>HA 是可选能力</b>：绑了实体就走真实下发，没绑就写本地状态（虚拟设备）。
 * 两条链路对前端是同一个接口 —— 页面不该关心客户装没装 HA。
 *
 * service 与 HA 的服务名对齐（turn_on / turn_off / set_cover_position / set_temperature），
 * 这样本地实现和真实下发共用一套前端调用。
 */
@Schema(description = "管理后台 - 点位设备控制 Request VO")
@Data
public class PlanItemControlReqVO {

    @Schema(description = "点位编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "点位编号不能为空")
    private Long itemId;

    @Schema(description = "服务名", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "turn_on")
    @NotBlank(message = "服务名不能为空")
    private String service;

    @Schema(description = "参数，如 {brightness_pct: 80} / {position: 50} / {temperature: 26}")
    private Map<String, Object> data;

}
