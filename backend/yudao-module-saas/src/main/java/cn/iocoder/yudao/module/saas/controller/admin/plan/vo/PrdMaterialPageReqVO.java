/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 材料库分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PrdMaterialPageReqVO extends PageParam {

    @Schema(description = "材料名称（模糊）")
    private String name;

    @Schema(description = "型号（模糊）")
    private String model;

    @Schema(description = "分类（精确）", example = "线缆")
    private String category;

    @Schema(description = "状态：0 有效 1 停用")
    private Integer status;
}
