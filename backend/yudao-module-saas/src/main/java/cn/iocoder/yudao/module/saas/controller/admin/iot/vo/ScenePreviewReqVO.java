/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 场景预览 Request VO（GET 查询参数）
 *
 * vars 是 JSON 字符串，例如 {"brightness":150}。放在 query 里而不是 body，
 * 是因为预览是「幂等读」操作，方便直接在浏览器里贴链接调试。
 * 注意：JSON 里的 & 与 = 需要前端 encodeURIComponent。
 */
@Schema(description = "管理后台 - 场景预览 Request VO")
@Data
public class ScenePreviewReqVO {

    @Schema(description = "场景编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long id;

    @Schema(description = "变量取值 JSON，可空（空则用变量定义的 default）", example = "{\"brightness\":150}")
    private String vars;

}
