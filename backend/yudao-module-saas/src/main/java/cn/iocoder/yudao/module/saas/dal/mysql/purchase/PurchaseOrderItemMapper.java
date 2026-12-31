/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.purchase;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PurchaseOrderItemMapper extends BaseMapperX<PurchaseOrderItemDO> {

    default List<PurchaseOrderItemDO> selectListByOrderId(Long orderId) {
        return selectList(new LambdaQueryWrapperX<PurchaseOrderItemDO>()
                .eq(PurchaseOrderItemDO::getOrderId, orderId)
                .orderByAsc(PurchaseOrderItemDO::getId));
    }

    /** 列表页批量取明细（一次 IN 查询，避免 N+1） */
    default List<PurchaseOrderItemDO> selectListByOrderIds(Collection<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<PurchaseOrderItemDO>()
                .in(PurchaseOrderItemDO::getOrderId, orderIds)
                .orderByAsc(PurchaseOrderItemDO::getId));
    }

    /** 物理删除：明细没有逻辑删除字段，删单就是真删 */
    default void deleteByOrderId(Long orderId) {
        delete(new LambdaQueryWrapperX<PurchaseOrderItemDO>()
                .eq(PurchaseOrderItemDO::getOrderId, orderId));
    }
}
