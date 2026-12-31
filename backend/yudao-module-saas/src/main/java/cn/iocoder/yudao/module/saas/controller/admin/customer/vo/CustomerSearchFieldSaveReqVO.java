/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 搜索字段 新增 / 修改 Request VO
 */
@Schema(description = "管理后台 - 客户搜索字段新增/修改 Request VO")
@Data
public class CustomerSearchFieldSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    /**
     * 筛选维度键
     *
     * 必须是 Service 白名单里的 10 个之一（name / phone / projectName / status /
     * level / channelId / houseType / stage / areaSize / nextFollowTime）。
     * 不在这里加 @Pattern：白名单在 Service 里维护，两边各写一份必然会漂，
     * 而 403 之外的错误文案由错误码统一给（能说清「支持哪些」）。
     */
    @Schema(description = "筛选维度键（内置维度之一）", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "status")
    @NotBlank(message = "筛选维度不能为空")
    private String fieldKey;

    @Schema(description = "筛选区显示名", requiredMode = Schema.RequiredMode.REQUIRED, example = "客户状态")
    @NotBlank(message = "显示名称不能为空")
    @Size(max = 64, message = "显示名称不能超过 64 字")
    private String fieldLabel;

    @Schema(description = "字段类型：1 文本 2 下拉 3 日期 4 数值",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "字段类型不能为空")
    private Integer fieldType;

    /** 仅下拉类型需要；其它类型传了也会被服务端清成 []，避免留下过期选项 */
    @Schema(description = "下拉候选（留空则用系统内置选项）", example = "[\"A 级\",\"B 级\"]")
    private List<String> options;

    @Schema(description = "排序值，小的在前；新增不传时排到末尾", example = "1")
    private Integer sort;

    @Schema(description = "是否启用：1 启用 0 停用", example = "1")
    private Integer enabled;
}
