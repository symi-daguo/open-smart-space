/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 售后类型 / 解决方式 新增修改 Request VO
 *
 * 两张表的字段完全一样（name/sort/status），共用一个 VO 是有意的：
 * 将来若某一方要加字段（例如类型加「默认紧急程度」），再拆开也不迟。
 */
@Schema(description = "管理后台 - 售后类型/解决方式 新增修改 Request VO")
@Data
public class AftersaleConfigSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "名称不能为空")
    private String name;

    @Schema(description = "排序，越小越靠前", example = "1")
    private Integer sort;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;

}
