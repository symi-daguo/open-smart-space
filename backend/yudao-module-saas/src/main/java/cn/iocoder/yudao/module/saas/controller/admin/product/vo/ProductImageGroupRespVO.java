/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 图片分组 Response VO（树形）")
@Data
public class ProductImageGroupRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "分组名称")
    private String name;

    @Schema(description = "父分组编号，0 表示顶级")
    private Long parentId;

    @Schema(description = "排序")
    private Integer sort;

    @Schema(description = "备注")
    private String remark;

    /**
     * 直属本组的图片数
     *
     * 和 totalImageCount 分开返回：删除分组时拦的是「本组还有图」，
     * 而左树上给用户看的是「本组 + 子组一共多少张」。
     * 只给一个数的话，用户看到父组有 20 张却删不掉（因为图都在子组里），会以为系统坏了。
     */
    @Schema(description = "直属本组的图片数")
    private Integer imageCount;

    @Schema(description = "本组及所有子组的图片总数")
    private Integer totalImageCount;

    @Schema(description = "子分组")
    private List<ProductImageGroupRespVO> children = new ArrayList<>();
}
