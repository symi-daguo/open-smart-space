/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 板块联动规则 Response VO
 */
@Schema(description = "管理后台 - 板块联动规则 Response VO")
@Data
public class LinkageRuleRespVO {

    @Schema(description = "规则编码", example = "acceptance.followup")
    private String code;

    @Schema(description = "规则名称")
    private String name;

    @Schema(description = "规则说明")
    private String description;

    @Schema(description = "触发时机说明")
    private String triggerDesc;

    @Schema(description = "当前租户是否启用")
    private Boolean enabled;

    @Schema(description = "自动建单使用的售后类型编号")
    private Long typeId;

    @Schema(description = "自动建单使用的售后类型名称（类型被删/停用时用于提示）")
    private String typeName;

    @Schema(description = "累计触发次数")
    private Integer triggerCount;

    @Schema(description = "最近一次触发时间")
    private LocalDateTime lastTriggerTime;

    @Schema(description = "最近一次触发结果")
    private String lastTriggerResult;

    @Schema(description = "最近一次触发产出的工单号")
    private String lastTriggerRef;

    @Schema(description = "依赖的板块名称（任一关闭则不能启用、不会触发）")
    private List<String> dependsOnNames;

    @Schema(description = "当前已关闭的依赖板块名称")
    private List<String> disabledDependNames;
}