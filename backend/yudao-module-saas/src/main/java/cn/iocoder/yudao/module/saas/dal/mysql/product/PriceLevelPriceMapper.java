/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.PriceLevelPriceDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PriceLevelPriceMapper extends BaseMapperX<PriceLevelPriceDO> {

    /** 某个产品下所有等级的覆盖价（覆盖价维护页一次拉全，避免逐等级查） */
    default List<PriceLevelPriceDO> selectListByProductId(Long productId) {
        return selectList(new LambdaQueryWrapperX<PriceLevelPriceDO>()
                .eq(PriceLevelPriceDO::getProductId, productId));
    }

    /** 批量取：客户产品库一页 20 个产品，逐个查就是 20 次往返 */
    default List<PriceLevelPriceDO> selectListByProductIds(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<PriceLevelPriceDO>()
                .in(PriceLevelPriceDO::getProductId, productIds));
    }

    default PriceLevelPriceDO selectByProductAndLevel(Long productId, Long priceLevelId) {
        if (productId == null || priceLevelId == null) {
            return null;
        }
        List<PriceLevelPriceDO> list = selectList(new LambdaQueryWrapperX<PriceLevelPriceDO>()
                .eq(PriceLevelPriceDO::getProductId, productId)
                .eq(PriceLevelPriceDO::getPriceLevelId, priceLevelId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 该等级下有多少条覆盖价（删等级前的引用校验） */
    default Long selectCountByLevelId(Long priceLevelId) {
        return selectCount(new LambdaQueryWrapperX<PriceLevelPriceDO>()
                .eq(PriceLevelPriceDO::getPriceLevelId, priceLevelId));
    }

}
