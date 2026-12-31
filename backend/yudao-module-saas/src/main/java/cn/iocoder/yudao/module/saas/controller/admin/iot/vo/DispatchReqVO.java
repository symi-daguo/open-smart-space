/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 下发请求 VO
 *
 * variables 传的是「这次要用什么值」，例如 {"brightness":150}；
 * 后端把它替换进 definition 的 {{brightness}} 占位符，替换后的结果既存进 payload（审计），
 * 也真的发给 HA。没传的变量用变量定义里的 default 兜底。
 */
@Schema(description = "管理后台 - 场景下发 Request VO")
@Data
public class DispatchReqVO {

    @Schema(description = "场景编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long sceneId;

    @Schema(description = "HA 实例编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long instanceId;

    @Schema(description = "下发到哪个项目（可空）", example = "1")
    private Long projectId;

    @Schema(description = "变量取值 JSON，可空", example = "{\"brightness\":150}")
    private String variables;

}
