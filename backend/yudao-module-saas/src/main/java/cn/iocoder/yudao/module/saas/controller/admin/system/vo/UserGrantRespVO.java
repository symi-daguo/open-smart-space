/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 员工个体授权 Response VO
 *
 * 把菜单名和权限串一起带出去：列表页只回 menuId 的话，
 * 前端要为每一行再查一次菜单，一页 10 行就是 10 个请求。
 */
@Schema(description = "管理后台 - 员工个体授权 Response VO")
@Data
public class UserGrantRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "员工编号", example = "2")
    private Long userId;

    @Schema(description = "权限点编号（system_menu.id）", example = "902301")
    private Long menuId;

    @Schema(description = "权限点名称", example = "财务报表查询")
    private String menuName;

    @Schema(description = "权限串", example = "saas:finance:report:query")
    private String permission;

    @Schema(description = "授权类型：1 额外授予 2 显式拒绝", example = "1")
    private Integer grantType;

    @Schema(description = "到期时间，为空表示永久有效")
    private LocalDateTime expireTime;

    @Schema(description = "是否已过期", example = "false")
    private Boolean expired;

    @Schema(description = "授权原因", example = "本月对账临时开通")
    private String reason;

    @Schema(description = "授权人编号", example = "1")
    private String creator;

    @Schema(description = "授权时间")
    private LocalDateTime createTime;

}
