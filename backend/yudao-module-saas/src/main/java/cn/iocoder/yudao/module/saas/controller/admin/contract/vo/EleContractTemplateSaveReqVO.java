/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 合同模板 新增/修改 Request VO")
@Data
public class EleContractTemplateSaveReqVO {

    @Schema(description = "编号，修改时必传")
    private Long id;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "家装施工合同（2026 版）")
    @NotBlank(message = "模板名称不能为空")
    @Size(max = 128, message = "模板名称不能超过 128 个字符")
    private String name;

    @Schema(description = "模板 PDF 地址（先调 upload-pdf 上传）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请先上传模板 PDF")
    private String pdfUrl;

    @Schema(description = "页数，留空由后端用 PDFBox 解析")
    private Integer pageCount;

    @Schema(description = "字段定义数组，坐标为 PDF 点（absolute）或百分比（percent）")
    private List<ContractFieldDef> fields;

    @Schema(description = "每页标注底图 {\"1\":\"url\"}，只给标注器用，不参与 PDF 渲染")
    private Map<String, String> baseImages;

    @Schema(description = "说明")
    @Size(max = 500, message = "说明不能超过 500 个字符")
    private String description;

    @Schema(description = "1 启用 0 停用，默认启用")
    private Integer enabled;

}
