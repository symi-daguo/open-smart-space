/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 巡检项（jsonb 元素）
 *
 * qualified 用 Boolean 而不是 0/1：这是「一项检查的结果」，
 * 三态（合格 / 不合格 / 还没填）在 PG 里天然由 NULL 表达，
 * 用整数会多出一个「0 到底是没填还是不合格」的歧义。
 */
@Schema(description = "管理后台 - 巡检项")
@Data
public class ProjectInspectionItemVO {

    @Schema(description = "巡检项名称", example = "线管固定间距")
    private String name;

    @Schema(description = "是否合格；null 表示未标记")
    private Boolean qualified;

    @Schema(description = "备注 / 不合格描述")
    private String remark;

    @Schema(description = "现场照片 URL 数组")
    private List<String> photos;

    @Schema(description = "整改期限：仅不合格项需要，用于自动生成的整改项")
    private LocalDate dueDate;

}
