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
 * 空间场景绑定请求 VO
 *
 * sceneId 与 nativeEntityId 至少填一个：绑本地场景走 sceneId，
 * 绑 HA 原生场景走 nativeEntityId；解绑传两者均为空。
 */
@Data
@Schema(description = "空间场景绑定请求")
public class SpaceSceneBindReqVO {

    @NotNull(message = "空间包编号不能为空")
    @Schema(description = "所属空间包编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long packageId;

    @NotBlank(message = "场景标识不能为空")
    @Schema(description = "包内场景标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private String sceneKey;

    @Schema(description = "绑定的本地场景 iot_scene.id")
    private Long sceneId;

    @Schema(description = "HA 原生场景实体 ID（scene.xxx）")
    private String nativeEntityId;

    @Schema(description = "提交时的记录版本号；用于乐观锁冲突校验")
    private Integer expectedRevision;
}
