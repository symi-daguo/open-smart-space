/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 设备下拉选项
 *
 * 只给「选择设备」用的最小字段集。
 * 设备列表页走 page 接口（带完整属性），这个接口专门给下拉/选择器用，
 * 必须带 keyword + limit —— 库里 1.2 万台设备，无限制地拉全表会把浏览器卡死。
 */
@Schema(description = "管理后台 - 设备下拉选项 Response VO")
@Data
public class DeviceSimpleRespVO {

    @Schema(description = "设备编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "设备名（HA 里的 friendly_name）", example = "客厅主灯")
    private String friendlyName;

    @Schema(description = "实体 ID", example = "light.ke_ting_zhu_deng")
    private String entityId;

    @Schema(description = "设备域（light / switch / sensor …）", example = "light")
    private String domain;

    @Schema(description = "所属 HA 实例编号", example = "1")
    private Long instanceId;
}
