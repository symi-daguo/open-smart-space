/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 验收单创建 / 修改 Request VO
 *
 * 阶段必须由前端从项目的施工矩阵里选（stageName），不让后端「猜一个当前阶段」：
 * 一个项目同时可能有多个阶段在验收，猜错就等于把 A 阶段的签字记到 B 阶段上。
 */
@Schema(description = "管理后台 - 项目验收单创建/修改 Request VO")
@Data
public class ProjectAcceptanceSaveReqVO {

    @Schema(description = "验收单编号，修改时必填")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择项目")
    private Long projectId;

    @Schema(description = "验收阶段名，取自项目施工矩阵", requiredMode = Schema.RequiredMode.REQUIRED, example = "管线敷设")
    @NotBlank(message = "请选择验收阶段")
    private String stageName;

    @Schema(description = "阶段顺序，不传时由服务端按施工矩阵补齐")
    private Integer stageSort;

    @Schema(description = "客户签字人姓名", example = "张先生")
    private String signerName;

    @Schema(description = "客户签字人电话", example = "13800138000")
    private String signerPhone;

    @Schema(description = "签字图片 URL")
    private String signImage;

    @Schema(description = "现场照片 URL 数组")
    private List<String> photos;

    @Schema(description = "整改项备注，结论为需整改/不通过时确认环节必填")
    private String reworkRemark;

    @Schema(description = "验收时间")
    private LocalDateTime acceptTime;

    @Schema(description = "备注")
    private String remark;

}
