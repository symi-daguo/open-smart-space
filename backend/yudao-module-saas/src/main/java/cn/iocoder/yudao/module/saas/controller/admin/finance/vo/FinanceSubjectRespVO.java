/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 收支科目 Response VO（两级树）
 *
 * 直接返回树而不是扁平列表：前端只需要「一级下面挂二级」这一种渲染，
 * 让每个调用方各自拼一次树，早晚有一处忘了按 sort 排序。
 */
@Schema(description = "管理后台 - 收支科目 Response VO")
@Data
public class FinanceSubjectRespVO {

    @Schema(description = "编号", example = "1001")
    private Long id;

    @Schema(description = "科目编码（即写进凭证收支类别的值）", example = "回款")
    private String code;

    @Schema(description = "科目名称", example = "回款")
    private String name;

    @Schema(description = "方向：1 收入 2 支出", example = "1")
    private Integer direction;

    @Schema(description = "上级科目编号；为空表示一级科目")
    private Long parentId;

    @Schema(description = "排序", example = "10")
    private Integer sort;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;

    @Schema(description = "系统内置：不可删除，只可停用", example = "true")
    private Boolean builtIn;

    @Schema(description = "子科目（仅一级科目有）")
    private List<FinanceSubjectRespVO> children;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
