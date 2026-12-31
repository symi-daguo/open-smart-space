/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 客户产品库分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerProductPageReqVO extends PageParam {

    @Schema(description = "客户编号；不传表示没选客户（前端应拦在前一步）")
    private Long customerId;

    @Schema(description = "产品名称 / 型号 / 条码关键字")
    private String keyword;

}
