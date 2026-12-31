/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductSpecDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface ProductSpecMapper extends BaseMapperX<ProductSpecDO> {

    default List<ProductSpecDO> selectListByProductId(Long productId) {
        return selectList(new LambdaQueryWrapperX<ProductSpecDO>()
                .eq(ProductSpecDO::getProductId, productId)
                .orderByAsc(ProductSpecDO::getSort)
                .orderByAsc(ProductSpecDO::getId));
    }

    default List<ProductSpecDO> selectListByProductIds(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ProductSpecDO>()
                .in(ProductSpecDO::getProductId, productIds)
                .orderByAsc(ProductSpecDO::getSort)
                .orderByAsc(ProductSpecDO::getId));
    }

    default void deleteByProductId(Long productId) {
        delete(new LambdaQueryWrapperX<ProductSpecDO>().eq(ProductSpecDO::getProductId, productId));
    }
}