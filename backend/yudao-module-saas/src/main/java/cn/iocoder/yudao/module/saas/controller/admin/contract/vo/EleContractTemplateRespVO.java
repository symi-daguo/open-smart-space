/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 合同模板 Response VO")
@Data
public class EleContractTemplateRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "模板名称")
    private String name;

    @Schema(description = "模板编号")
    private String templateNo;

    @Schema(description = "模板 PDF 地址")
    private String pdfUrl;

    @Schema(description = "页数")
    private Integer pageCount;

    /**
     * 字段定义（已解析成对象，不是 JSON 字符串）
     *
     * 前端拿到的是数组，不需要自己 JSON.parse；jsonb 的编解码在 Service 里做，
     * 顺手也挡住了「库里有半截 JSON」的脏数据（解析失败返回空数组而不是 500）。
     */
    @Schema(description = "字段定义数组")
    private List<ContractFieldDef> fields;

    @Schema(description = "每页标注底图")
    private Map<String, String> baseImages;

    @Schema(description = "说明")
    private String description;

    @Schema(description = "1 启用 0 停用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
