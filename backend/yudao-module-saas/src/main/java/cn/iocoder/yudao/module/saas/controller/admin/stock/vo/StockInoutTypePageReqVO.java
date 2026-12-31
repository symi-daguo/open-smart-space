/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 出入库类型分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockInoutTypePageReqVO extends PageParam {

    @Schema(description = "名称（模糊）", example = "入库")
    private String name;

    @Schema(description = "编码（模糊）", example = "IN")
    private String code;

    @Schema(description = "方向：1 入 2 出")
    private Integer direction;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

}
