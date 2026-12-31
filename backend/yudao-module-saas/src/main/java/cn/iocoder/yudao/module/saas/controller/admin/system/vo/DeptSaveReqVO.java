/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 部门新增/修改 Request VO")
@Data
public class DeptSaveReqVO {

    @Schema(description = "部门编号，新增时为空", example = "100")
    private Long id;

    @Schema(description = "部门名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "示例门店")
    @NotBlank(message = "部门名称不能为空")
    @Size(max = 30, message = "部门名称长度不能超过 30 个字符")
    private String name;

    /**
     * 父部门编号，null 或 0 表示顶层。
     *
     * 前端调「调整上级」时不走这个字段，走 /move 接口 ——
     * 因为移动需要单独做防成环校验，混在 update 里容易被前端漏传 parentId 直接抹成 0。
     */
    @Schema(description = "父部门编号，0 或空表示顶层", example = "101")
    private Long parentId;

    @Schema(description = "显示顺序，小的在前", example = "1")
    private Integer sort;

    @Schema(description = "负责人用户编号")
    private Long leaderUserId;

    @Schema(description = "联系电话", example = "021-88888888")
    @Size(max = 20, message = "联系电话长度不能超过 20 个字符")
    private String phone;

    @Schema(description = "邮箱", example = "pudong@example.com")
    @Size(max = 50, message = "邮箱长度不能超过 50 个字符")
    private String email;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;
}
