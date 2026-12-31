/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 空间树节点 Response VO
 *
 * 左树 / 级联选择器都用这个结构。children 为空时给空数组而不是 null，
 * 前端 el-tree 的 leaf 判断不用再兜一层。
 */
@Schema(description = "管理后台 - 空间树节点 Response VO")
@Data
public class SpaceTreeRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "所属项目编号", example = "2048")
    private Long projectId;

    @Schema(description = "上级空间编号，0 表示根节点", example = "0")
    private Long parentId;

    @Schema(description = "空间名称", example = "客厅")
    private String name;

    @Schema(description = "空间类型：1 城市 2 楼栋 3 楼层 4 房间 9 其他", example = "4")
    private Integer spaceType;

    @Schema(description = "空间类型名称", example = "房间")
    private String spaceTypeName;

    @Schema(description = "物化路径", example = "/100/205/301/")
    private String path;

    @Schema(description = "层级，从 1 开始", example = "3")
    private Integer level;

    @Schema(description = "同级排序", example = "0")
    private Integer sort;

    @Schema(description = "挂在该空间上的 HA 实例数", example = "1")
    private Integer instanceCount;

    @Schema(description = "挂在该空间实例下的设备数", example = "28")
    private Integer deviceCount;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "子空间")
    private List<SpaceTreeRespVO> children = new ArrayList<>();

}
