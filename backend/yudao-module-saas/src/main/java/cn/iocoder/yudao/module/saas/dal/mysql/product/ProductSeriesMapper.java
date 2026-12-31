/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.product;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductSeriesDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ProductSeriesMapper extends BaseMapperX<ProductSeriesDO> {

    default List<ProductSeriesDO> selectListOrdered() {
        return selectList(new LambdaQueryWrapperX<ProductSeriesDO>()
                .orderByAsc(ProductSeriesDO::getSort)
                .orderByAsc(ProductSeriesDO::getId));
    }
}