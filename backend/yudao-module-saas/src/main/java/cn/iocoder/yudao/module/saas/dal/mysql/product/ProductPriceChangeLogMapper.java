/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductPriceChangeLogDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProductPriceChangeLogMapper extends BaseMapperX<ProductPriceChangeLogDO> {

    default List<ProductPriceChangeLogDO> selectListByProductId(Long productId, int limit) {
        return selectList(new LambdaQueryWrapperX<ProductPriceChangeLogDO>()
                .eqIfPresent(ProductPriceChangeLogDO::getProductId, productId)
                .orderByDesc(ProductPriceChangeLogDO::getId)
                .last("LIMIT " + limit));
    }
}