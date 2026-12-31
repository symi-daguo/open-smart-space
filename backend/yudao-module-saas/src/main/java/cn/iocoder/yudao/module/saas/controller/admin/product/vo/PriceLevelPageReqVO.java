/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 价格等级分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PriceLevelPageReqVO extends PageParam {

    @Schema(description = "等级名称（模糊）")
    private String name;

    @Schema(description = "等级编码（模糊）")
    private String code;

    @Schema(description = "状态：0 启用 1 停用；不传表示全部")
    private Integer status;

}
