/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface StockTakeItemMapper extends BaseMapperX<StockTakeItemDO> {

    /**
     * 一张盘点单的全部明细
     *
     * 排序刻意「按产品 + 批次」而不是 id：生成的顺序取决于余额表的物理顺序，
     * 仓管员按货架走的时候，同产品的几个批次排在一起才好找。
     */
    default List<StockTakeItemDO> selectListByTakeId(Long takeId) {
        return selectList(new LambdaQueryWrapperX<StockTakeItemDO>()
                .eq(StockTakeItemDO::getTakeId, takeId)
                .orderByAsc(StockTakeItemDO::getProductId)
                .orderByAsc(StockTakeItemDO::getBatchNo)
                .orderByAsc(StockTakeItemDO::getId));
    }

    /**
     * 未录入实盘数的行数：提交审核前必须为 0
     *
     * 用 count(actual_qty is null) 而不是遍历 Java：明细可能上百行，
     * 但这里只需要一个数字。注意 actual_qty = 0 是「盘了，一件不剩」，不算未录入。
     */
    default Long selectCountUncounted(Long takeId) {
        return selectCount(new LambdaQueryWrapperX<StockTakeItemDO>()
                .eq(StockTakeItemDO::getTakeId, takeId)
                .isNull(StockTakeItemDO::getActualQty));
    }

}
