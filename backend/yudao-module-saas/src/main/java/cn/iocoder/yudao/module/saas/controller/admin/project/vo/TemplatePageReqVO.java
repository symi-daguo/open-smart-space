/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 施工模板分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class TemplatePageReqVO extends PageParam {

    @Schema(description = "模板名称（模糊）", example = "标准")
    private String name;

    @Schema(description = "状态：0 启用 1 停用", example = "0")
    private Integer status;
}
