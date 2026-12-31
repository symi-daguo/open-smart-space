/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 绑定 HA 实例到项目 / 空间 Request VO
 *
 * 两种挂法：
 *   spaceId 为空  → 项目级，整店一个 HA 管全场；
 *   spaceId 有值  → 空间级，这个 HA 只管这个房间（或这层楼，含它下面的子空间）。
 *
 * projectId 单独传而不是从空间里推：
 *   spaceId 允许为空，这时候没有地方能推出项目，必须显式给。
 *   非空时后端会校验「空间属于这个项目」，防止把实例挂到别人家的空间上。
 */
@Schema(description = "管理后台 - 空间绑定 HA 实例 Request VO")
@Data
public class SpaceBindInstanceReqVO {

    @Schema(description = "HA 实例编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "HA 实例不能为空")
    private Long instanceId;

    @Schema(description = "所属项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "所属项目不能为空")
    private Long projectId;

    @Schema(description = "空间编号，留空表示挂在项目级（管全场）", example = "301")
    private Long spaceId;

}
