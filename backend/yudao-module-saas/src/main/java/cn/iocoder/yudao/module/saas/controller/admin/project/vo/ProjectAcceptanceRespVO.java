/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 项目验收单 Response VO")
@Data
public class ProjectAcceptanceRespVO {

    @Schema(description = "验收单编号")
    private Long id;

    @Schema(description = "验收单号")
    private String acceptanceNo;

    @Schema(description = "项目编号")
    private Long projectId;
    @Schema(description = "项目名称")
    private String projectName;
    @Schema(description = "项目状态：1 待开工 2 施工中 3 已完成 4 已作废")
    private Integer projectStatus;

    @Schema(description = "验收阶段名")
    private String stageName;
    @Schema(description = "阶段顺序")
    private Integer stageSort;

    @Schema(description = "状态：1 草稿 2 待确认 3 已通过 4 需整改 5 不通过 6 已作废")
    private Integer status;
    @Schema(description = "状态文案，前端直接展示，不用再维护一份映射")
    private String statusLabel;

    @Schema(description = "客户签字人姓名")
    private String signerName;
    @Schema(description = "客户签字人电话")
    private String signerPhone;
    @Schema(description = "签字图片 URL")
    private String signImage;
    @Schema(description = "现场照片 URL 数组")
    private List<String> photos;

    @Schema(description = "整改项备注")
    private String reworkRemark;

    @Schema(description = "验收时间")
    private LocalDateTime acceptTime;

    @Schema(description = "制单人编号")
    private Long operatorId;
    @Schema(description = "制单人姓名")
    private String operatorName;

    @Schema(description = "确认人编号")
    private Long confirmUserId;
    @Schema(description = "确认人姓名")
    private String confirmUserName;
    @Schema(description = "确认时间")
    private LocalDateTime confirmTime;
    @Schema(description = "确认意见")
    private String confirmRemark;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
