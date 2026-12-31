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
 * 空间对象绑定保存请求 VO（spec §5 /object/binding）
 *
 * 解绑条件：unbind=true，或 deviceId 与 entityId 同时为空。
 * 定位设备：优先 deviceId；否则按 (instanceId, entityId) 查 iot_device。
 * 域不匹配默认拒绝，force=true 时允许跨域绑定。
 */
@Data
@Schema(description = "空间对象绑定保存请求")
public class SpaceBindingSaveReqVO {

    @NotNull(message = "空间包编号不能为空")
    @Schema(description = "所属空间包编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long packageId;

    @NotBlank(message = "对象标识不能为空")
    @Schema(description = "包内对象标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private String objectId;

    @Schema(description = "绑定的本地设备 iot_device.id；与 entityId 至少提供一个（解绑除外）")
    private Long deviceId;

    @Schema(description = "绑定设备所属 HA 实例；不传则取设备所属实例")
    private Long instanceId;

    @Schema(description = "HA 实体 ID；deviceId 缺省时按 (instanceId, entityId) 定位设备")
    private String entityId;

    @Schema(description = "绑定来源：manual / auto，默认 manual")
    private String source;

    @Schema(description = "force=true 时跨域绑定不做域校验")
    private Boolean force;

    @Schema(description = "unbind=true 表示解绑当前对象")
    private Boolean unbind;

    @Schema(description = "提交时的记录版本号；用于乐观锁冲突校验")
    private Integer expectedRevision;
}
