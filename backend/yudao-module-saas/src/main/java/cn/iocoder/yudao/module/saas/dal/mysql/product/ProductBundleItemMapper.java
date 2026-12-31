/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductBundleItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface ProductBundleItemMapper extends BaseMapperX<ProductBundleItemDO> {

    default List<ProductBundleItemDO> selectListByPackageId(Long packageProductId) {
        return selectList(new LambdaQueryWrapperX<ProductBundleItemDO>()
                .eq(ProductBundleItemDO::getPackageProductId, packageProductId)
                .orderByAsc(ProductBundleItemDO::getSort)
                .orderByAsc(ProductBundleItemDO::getId));
    }

    default List<ProductBundleItemDO> selectListByPackageIds(Collection<Long> packageProductIds) {
        if (packageProductIds == null || packageProductIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<ProductBundleItemDO>()
                .in(ProductBundleItemDO::getPackageProductId, packageProductIds)
                .orderByAsc(ProductBundleItemDO::getSort)
                .orderByAsc(ProductBundleItemDO::getId));
    }

    default void deleteByPackageId(Long packageProductId) {
        delete(new LambdaQueryWrapperX<ProductBundleItemDO>()
                .eq(ProductBundleItemDO::getPackageProductId, packageProductId));
    }
}