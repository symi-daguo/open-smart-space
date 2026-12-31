/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 品牌知识库配置分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class BrandKbConfigPageReqVO extends PageParam {

    @Schema(description = "配置名，模糊匹配")
    private String name;

    @Schema(description = "品牌编号")
    private Long brandId;

    @Schema(description = "是否启用")
    private Boolean enabled;
}
