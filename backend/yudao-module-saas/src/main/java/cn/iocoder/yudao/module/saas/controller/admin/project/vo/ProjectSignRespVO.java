/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 项目签约 Response VO
 *
 * 只回三样：合同 id、合同编号、签约状态。
 * 前端拿 contractId 拼跳转链接（/contract/list?id=...），拿编号给用户看，
 * 拿 signStatus 决定按钮是否要重绘成「签约中」。不回整份合同：
 * 那是「电子合同」页的事，两个页面各回一份迟早会出现不一致的两份真相。
 */
@Schema(description = "管理后台 - 项目签约 Response VO")
@Data
public class ProjectSignRespVO {

    @Schema(description = "项目编号", example = "1024")
    private Long projectId;

    @Schema(description = "合同编号（ele_contract.id）", example = "2048")
    private Long contractId;

    @Schema(description = "合同单号", example = "HT202610290001")
    private String contractNo;

    @Schema(description = "合同标题")
    private String title;

    @Schema(description = "签约状态：1 未签约 2 签约中 3 已签约", example = "2")
    private Integer signStatus;

}
