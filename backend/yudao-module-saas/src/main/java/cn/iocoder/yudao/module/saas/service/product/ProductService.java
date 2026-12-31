/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.BrandDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.CategoryDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

public interface ProductService {

    Long createProduct(@Valid ProductSaveReqVO reqVO);

    void updateProduct(@Valid ProductSaveReqVO reqVO);

    void deleteProduct(Long id);

    void deleteProductList(Collection<Long> ids);

    ProductDO getProduct(Long id);

    PageResult<ProductDO> getProductPage(ProductPageReqVO reqVO);

    /**
     * 供方案选品用的产品列表（只返回有效产品）
     *
     * @param keyword 名称 / 型号 / 条码模糊匹配，空则不限
     * @param limit   返回条数上限（调用方负责夹在合理区间）
     */
    List<ProductDO> getProductList(String keyword, int limit);

    /** 品牌下拉 */
    List<BrandDO> getBrandList();

    /** 类别下拉（树形，前端自己组装） */
    List<CategoryDO> getCategoryList();
}
