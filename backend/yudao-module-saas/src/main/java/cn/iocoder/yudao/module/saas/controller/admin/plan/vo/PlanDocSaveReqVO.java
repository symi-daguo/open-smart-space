/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 保存交付册
 *
 * <p>只允许改文案页的标题、正文、要点、引言、讲解稿，以及每页是否启用。
 * 数据页的正文由服务端实时装配，前端传什么都不采用 —— 校验在服务端做，
 * 不能指望前端不传。
 */
@Data
@Schema(description = "管理后台 - 保存方案交付册")
public class PlanDocSaveReqVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "方案编号不能为空")
    private Long planId;

    @Schema(description = "主题键，空表示不改", example = "B")
    private String theme;

    @Schema(description = "页列表（顺序即册子页序）")
    private List<PlanDocRespVO.PageVO> pages = new ArrayList<>();
}
