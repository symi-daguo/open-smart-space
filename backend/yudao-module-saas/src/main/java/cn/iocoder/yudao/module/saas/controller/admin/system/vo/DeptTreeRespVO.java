/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 组织树节点 Response VO")
@Data
public class DeptTreeRespVO {

    @Schema(description = "部门编号", example = "100")
    private Long id;

    @Schema(description = "部门名称", example = "示例门店")
    private String name;

    @Schema(description = "父部门编号，0 表示顶层", example = "101")
    private Long parentId;

    @Schema(description = "显示顺序", example = "1")
    private Integer sort;

    @Schema(description = "负责人编号")
    private Long leaderUserId;

    @Schema(description = "负责人姓名（树展示用，避免前端再按 id 反查）")
    private String leaderName;

    @Schema(description = "联系电话")
    private String phone;

    @Schema(description = "邮箱")
    private String email;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

    @Schema(description = "本部门直属员工数")
    private Long userCount;

    @Schema(description = "直属下级部门数")
    private Long childCount;

    @Schema(description = "下级节点")
    private List<DeptTreeRespVO> children;
}
