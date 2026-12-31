/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 导出 PPTX 时附带的前端 3D 实时画面快照
 *
 * <p>只接受 {@code data:image/jpeg;base64,...} 或 {@code data:image/png;base64,...}；
 * 体积、格式与像素尺寸在 {@code PlanSharePptxService#decodeSnapshot} 中校验。
 */
@Schema(description = "客户分享页 - 导出 PPTX 请求（含 3D 快照）")
@Data
public class PlanShareSnapshotReqVO {

    @Schema(description = "3D 画面快照 data URL（JPEG/PNG）")
    private String snapshot;

}
