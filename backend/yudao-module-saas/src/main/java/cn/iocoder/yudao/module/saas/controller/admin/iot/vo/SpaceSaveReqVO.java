/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 空间新增 / 修改 Request VO
 *
 * projectId 必填：空间不是全局资产，它永远属于某个门店 / 客户项目。
 * parentId 传 0 或 null 表示建在根上（城市级）。
 *
 * 这里没有 path / level 字段 —— 它们是派生值，由后端按父级算出来，
 * 前端传什么都会被忽略（不然一次手抖就能把整棵树的路径写乱）。
 */
@Schema(description = "管理后台 - 空间新增/修改 Request VO")
@Data
public class SpaceSaveReqVO {

    @Schema(description = "编号，修改时必填", example = "1024")
    private Long id;

    @Schema(description = "所属项目编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "所属项目不能为空")
    private Long projectId;

    @Schema(description = "上级空间编号，0 表示根节点", example = "0")
    private Long parentId;

    @Schema(description = "空间名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "客厅")
    @NotBlank(message = "空间名称不能为空")
    @Size(max = 64, message = "空间名称不能超过 64 字")
    private String name;

    @Schema(description = "空间类型：1 城市 2 楼栋 3 楼层 4 房间 9 其他",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "4")
    @NotNull(message = "空间类型不能为空")
    private Integer spaceType;

    @Schema(description = "同级排序，小的在前", example = "0")
    private Integer sort;

    @Schema(description = "备注", example = "朝南，带地暖")
    @Size(max = 256, message = "备注不能超过 256 字")
    private String remark;

}
