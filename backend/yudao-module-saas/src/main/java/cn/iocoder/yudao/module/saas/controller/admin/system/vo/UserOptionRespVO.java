/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 员工下拉项 Response VO（授权页左侧用户列表）
 *
 * 为什么不复用 /system/user/page：
 *   那个接口要 {@code system:user:list} 权限，而"能核对谁能做什么"和"能维护账号"
 *   不是同一件事（门店督导该能核对授权，但不该能改账号）。这里只回四个只读字段，
 *   用个体授权自己的 {@code saas:system:user-grant:query} 权限点盯着。
 */
@Schema(description = "管理后台 - 员工下拉项 Response VO")
@Data
public class UserOptionRespVO {

    @Schema(description = "员工编号", example = "2")
    private Long id;

    @Schema(description = "登录账号", example = "zhangsan")
    private String username;

    @Schema(description = "姓名", example = "张三")
    private String nickname;

    @Schema(description = "手机号", example = "13800138000")
    private String mobile;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;

}
