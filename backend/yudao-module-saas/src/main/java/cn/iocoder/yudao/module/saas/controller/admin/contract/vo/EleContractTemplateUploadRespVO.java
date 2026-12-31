/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

@Schema(description = "管理后台 - 模板 PDF 上传 Response VO")
@Data
@AllArgsConstructor
public class EleContractTemplateUploadRespVO {

    @Schema(description = "PDF 访问地址", requiredMode = Schema.RequiredMode.REQUIRED)
    private String url;

    @Schema(description = "页数，前端标注器据此决定有几步", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer pageCount;

}
