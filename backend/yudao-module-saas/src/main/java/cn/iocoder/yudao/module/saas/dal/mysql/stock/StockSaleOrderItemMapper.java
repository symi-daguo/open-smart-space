/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface StockSaleOrderItemMapper extends BaseMapperX<StockSaleOrderItemDO> {

    /** 明细按行序返回（id 递增 = 录入顺序），页面上的行序不能每次刷新都变 */
    default List<StockSaleOrderItemDO> selectListByOrderId(Long orderId) {
        return selectList(new LambdaQueryWrapperX<StockSaleOrderItemDO>()
                .eq(StockSaleOrderItemDO::getOrderId, orderId)
                .orderByAsc(StockSaleOrderItemDO::getId));
    }

    /**
     * 改单时整单重写：先删旧行再插新行
     *
     * 用逻辑删除而不是物理删除 —— 单据改过几版、原来那行长什么样，审计要看得到。
     * 明细表没有「同单同产品唯一」约束，所以逻辑删除不会和 uk_ 冲突。
     */
    default int deleteByOrderId(Long orderId) {
        return delete(new LambdaQueryWrapperX<StockSaleOrderItemDO>()
                .eq(StockSaleOrderItemDO::getOrderId, orderId));
    }

}
