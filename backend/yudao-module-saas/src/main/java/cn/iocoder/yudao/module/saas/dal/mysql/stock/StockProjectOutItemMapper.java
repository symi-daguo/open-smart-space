/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockProjectOutItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface StockProjectOutItemMapper extends BaseMapperX<StockProjectOutItemDO> {

    default List<StockProjectOutItemDO> selectListByOutId(Long outId) {
        return selectList(new LambdaQueryWrapperX<StockProjectOutItemDO>()
                .eq(StockProjectOutItemDO::getOutId, outId)
                .orderByAsc(StockProjectOutItemDO::getId));
    }

    /** 改单整单重写：逻辑删除旧行，审计看得到改之前的样子 */
    default int deleteByOutId(Long outId) {
        return delete(new LambdaQueryWrapperX<StockProjectOutItemDO>()
                .eq(StockProjectOutItemDO::getOutId, outId));
    }

}
