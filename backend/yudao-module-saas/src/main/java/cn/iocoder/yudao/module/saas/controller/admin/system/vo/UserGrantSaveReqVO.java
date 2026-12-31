/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 员工个体授权 批量授予 Request VO
 *
 * 一次只针对一个员工（授权是「给这个人开 X、Y、Z」，跨员工批量授予会把审计记乱），
 * 但支持勾多个权限点 —— 前端权限树是多选的，一次提交一条请求。
 */
@Schema(description = "管理后台 - 员工个体授权 批量授予 Request VO")
@Data
public class UserGrantSaveReqVO {

    @Schema(description = "员工编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "请选择要授权的员工")
    private Long userId;

    @Schema(description = "权限点编号数组（system_menu.id，必须是 type=3 的按钮）",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请至少选择一个权限点")
    private List<Long> menuIds;

    @Schema(description = "授权类型：1 额外授予 2 显式拒绝", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择授权类型")
    private Integer grantType;

    @Schema(description = "到期时间，为空表示永久有效", example = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expireTime;

    /**
     * 必填，不为空。
     *
     * 审计要求：半年后没人记得「当时为什么给他开财务报表」，
     * 而「谁开的」能从 creator 里查出来 —— 原因查不出来。
     */
    @Schema(description = "授权原因", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "本月对账，临时开通财务报表")
    @NotBlank(message = "请填写授权原因")
    @Size(max = 200, message = "授权原因不能超过 200 字")
    private String reason;

}
