/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "管理后台 - 生成 PDF Response VO")
@Data
@AllArgsConstructor
public class EleContractPdfRespVO {

    @Schema(description = "生成的 PDF 地址", requiredMode = Schema.RequiredMode.REQUIRED)
    private String pdfUrl;

    @Schema(description = "该 PDF 的 SHA-256，签署后会随合同一起存档", requiredMode = Schema.RequiredMode.REQUIRED)
    private String contentHash;

}
