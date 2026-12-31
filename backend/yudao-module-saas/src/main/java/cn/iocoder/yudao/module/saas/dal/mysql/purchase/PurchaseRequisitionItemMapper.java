/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.purchase;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseRequisitionItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PurchaseRequisitionItemMapper extends BaseMapperX<PurchaseRequisitionItemDO> {

    default List<PurchaseRequisitionItemDO> selectListByReqId(Long reqId) {
        return selectList(new LambdaQueryWrapperX<PurchaseRequisitionItemDO>()
                .eq(PurchaseRequisitionItemDO::getReqId, reqId)
                .orderByAsc(PurchaseRequisitionItemDO::getId));
    }

    /**
     * 整单替换明细：先删后插，不做增量 diff
     *
     * 这张表有 @TableLogic 的 deleted 列，所以 delete(wrapper) 是逻辑删除，
     * 历史行仍在库里可追溯（要货单允许驳回后反复改，改动历史有价值）。
     */
    default void deleteByReqId(Long reqId) {
        delete(new LambdaQueryWrapperX<PurchaseRequisitionItemDO>()
                .eq(PurchaseRequisitionItemDO::getReqId, reqId));
    }

    /** 列表页批量取明细（一次 IN 查询，避免一页 20 行再发 20 次查询） */
    default List<PurchaseRequisitionItemDO> selectListByReqIds(Collection<Long> reqIds) {
        if (reqIds == null || reqIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<PurchaseRequisitionItemDO>()
                .in(PurchaseRequisitionItemDO::getReqId, reqIds));
    }

}
