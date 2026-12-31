/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductImportReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductImportRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductPageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.CustomerProductSaveReqVO;

import java.util.Collection;
import java.util.List;

/**
 * 客户产品库 Service
 *
 * 业务含义：业务员给某个客户单独维护一份可用产品清单（可带专属价），
 * 客户在小程序里看到的就是这份。
 *
 * 展示规则：客户没有专属清单 → 回落到公司产品库（scope = 2）；
 * 有清单 → 只显示清单内的产品，绝不混着显示 ——
 * 混着显示的话，「这个客户能不能买这个产品」这个问题就没有答案了。
 */
public interface CustomerProductService {

    /** 分页；fallback = true 表示该客户还没建清单，列表来自公司产品库 */
    CustomerProductPageRespVO getCustomerProductPage(CustomerProductPageReqVO reqVO);

    Long createCustomerProduct(CustomerProductSaveReqVO reqVO);

    void updateCustomerProduct(CustomerProductSaveReqVO reqVO);

    void deleteCustomerProduct(Long id);

    void deleteCustomerProductList(Collection<Long> ids);

    /** 从公司产品库批量导入（重复的自动跳过，重跑不会加重复行） */
    CustomerProductImportRespVO importFromCompany(CustomerProductImportReqVO reqVO);

    /** 导入弹窗的可选产品：公司产品库中、且尚未加入该客户清单的产品 */
    List<CustomerProductRespVO> getCompanyCandidates(Long customerId, String keyword, Integer limit);

}
