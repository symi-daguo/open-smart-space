/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 客户产品库分页响应
 *
 * 没有直接复用 PageResult：还要告诉前端「这一页到底来自客户专属清单，还是回落到公司产品库」。
 * 不用 PageResult 硬塞一个字段，是因为 PageResult 是全项目共用的壳，
 * 给某一页加业务语义会污染其他地方。
 */
@Schema(description = "管理后台 - 客户产品库分页 Response VO")
@Data
public class CustomerProductPageRespVO {

    @Schema(description = "true 表示该客户还没有专属清单，当前列表是公司产品库的回落展示")
    private Boolean fallback;

    private Long total;

    private List<CustomerProductRespVO> list;

}
