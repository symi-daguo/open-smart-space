/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductScopeUpdateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductScopeUpdateRespVO;

/**
 * 公司产品库 Service
 *
 * 不新开表：可见范围沿用 prd_product.scope —— 1 私有 / 2 公司公开。
 * 这一层只做两件事：列出 scope = 2 的产品、批量改可见范围（含「被客户引用就不许转私有」的拦截）。
 */
public interface CompanyProductStoreService {

    /** 公司产品库分页（强制 scope = 2，忽略前端传的 scope） */
    PageResult<ProductRespVO> getCompanyProductPage(ProductPageReqVO reqVO);

    /**
     * 批量修改可见范围
     *
     * 1. 设为公开只有平台租户能做（与 ProductServiceImpl.normalizeScope 的口径一致）；
     * 2. 设为私有时，若产品已被客户产品库引用 → 拦截，并说明被哪几个客户引用。
     */
    ProductScopeUpdateRespVO updateScope(ProductScopeUpdateReqVO reqVO);

}
