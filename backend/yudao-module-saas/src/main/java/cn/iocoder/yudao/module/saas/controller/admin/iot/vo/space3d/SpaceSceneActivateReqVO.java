/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo.space3d;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 场景激活请求 VO（spec §5 /scene/activate）
 */
@Data
@Schema(description = "场景激活请求")
public class SpaceSceneActivateReqVO {

    @NotNull(message = "空间包编号不能为空")
    @Schema(description = "所属空间包编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long packageId;

    @NotBlank(message = "场景标识不能为空")
    @Schema(description = "包内场景标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private String sceneKey;

    @Schema(description = "执行场景的 HA 实例编号；不传取包绑定实例")
    private Long instanceId;

    @Schema(description = "dryRun=true 只做解析与校验，不实际调用 HA")
    private Boolean dryRun;
}
