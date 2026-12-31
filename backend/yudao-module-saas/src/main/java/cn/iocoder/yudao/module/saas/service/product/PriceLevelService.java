/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.product;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PriceLevelPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.PriceLevelSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductLevelPriceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.product.vo.ProductLevelPriceSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PriceLevelDO;

import java.util.List;

/**
 * 价格等级 Service
 *
 * 两条铁律：
 *   1. 租户内编码唯一、默认等级最多一个；
 *   2. 等级价只在读取时现算（折扣率 × 最低零售价），只有人手动覆盖过的才落库 ——
 *      这样改折扣率立刻对全部未覆盖产品生效，不需要批量刷价。
 */
public interface PriceLevelService {

    PageResult<PriceLevelDO> getPriceLevelPage(PriceLevelPageReqVO reqVO);

    /** 启用中的等级，下拉用 */
    List<PriceLevelDO> getEnabledPriceLevelList();

    PriceLevelDO getPriceLevel(Long id);

    Long createPriceLevel(PriceLevelSaveReqVO reqVO);

    void updatePriceLevel(PriceLevelSaveReqVO reqVO);

    /**
     * 删除等级
     *
     * 被客户或覆盖价引用时不允许删（会留下无法解释的价格），只能停用。
     */
    void deletePriceLevel(Long id);

    /** 启用 / 停用。停用默认等级时会顺带摘掉它的默认标记，避免「默认等级不可用」的死角 */
    void updatePriceLevelStatus(Long id, Integer status);

    /** 某产品在各等级下的自动价 / 覆盖价 / 最终价（产品表单的「等级价」区块用） */
    List<ProductLevelPriceRespVO> getProductLevelPrices(Long productId);

    /** 维护覆盖价：price 为空表示清除覆盖，回到按折扣自动算 */
    void saveProductLevelPrices(ProductLevelPriceSaveReqVO reqVO);

}
