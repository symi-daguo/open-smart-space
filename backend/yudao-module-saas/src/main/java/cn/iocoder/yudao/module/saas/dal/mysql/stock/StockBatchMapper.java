/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBatchDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;

@Mapper
public interface StockBatchMapper extends BaseMapperX<StockBatchDO> {

    default PageResult<StockBatchDO> selectPage(StockBatchPageReqVO reqVO) {
        LambdaQueryWrapperX<StockBatchDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eqIfPresent(StockBatchDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(StockBatchDO::getProductId, reqVO.getProductId())
                .likeIfPresent(StockBatchDO::getBatchNo,
                        StringUtils.hasText(reqVO.getBatchNo()) ? reqVO.getBatchNo().trim() : null);
        // 只列还有货的批次是仓管员最常用的视角；needZero 时才把 0 库存的批次也翻出来
        if (!Boolean.TRUE.equals(reqVO.getIncludeZero())) {
            wrapper.ne(StockBatchDO::getQuantity, 0);
        }
        // 有效期升序：快过期的排前面，与出库时的 FEFO 建议一致
        wrapper.orderByAsc(StockBatchDO::getExpireDate).orderByDesc(StockBatchDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 按「仓库 + 产品 + 批次号」查唯一行
     *
     * warehouseId 为空时查历史无仓库的行：升级前的批次台账没有仓库维度，
     * 保留这个分支才能继续读它们，而不是让所有历史批次突然「查不到」。
     */
    default StockBatchDO selectByWarehouseProductAndBatch(Long warehouseId, Long productId, String batchNo) {
        LambdaQueryWrapperX<StockBatchDO> wrapper = new LambdaQueryWrapperX<StockBatchDO>()
                .eq(StockBatchDO::getProductId, productId)
                .eq(StockBatchDO::getBatchNo, batchNo);
        if (warehouseId == null) {
            wrapper.isNull(StockBatchDO::getWarehouseId);
        } else {
            wrapper.eq(StockBatchDO::getWarehouseId, warehouseId);
        }
        wrapper.last("LIMIT 1");
        List<StockBatchDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 某产品的全部有货批次，按有效期升序（FEFO 顺序）
     *
     * 有效期为空（不限期）的批次靠 PG 的 ASC 默认（NULLS LAST）自动排到最后：
     * 它们不会先过期，没必要占用优先出库的名额。
     */
    default List<StockBatchDO> selectListByProductFefo(Long productId) {
        return selectList(new LambdaQueryWrapperX<StockBatchDO>()
                .eq(StockBatchDO::getProductId, productId)
                .gt(StockBatchDO::getQuantity, 0)
                .orderByAsc(StockBatchDO::getExpireDate)
                .orderByAsc(StockBatchDO::getId));
    }

    /** 一次取多个产品的批次，供账实核对做批量聚合（避免逐产品查） */
    default List<StockBatchDO> selectListByProductIds(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapperX<StockBatchDO>()
                .in(StockBatchDO::getProductId, productIds));
    }

    /**
     * 批次数量原子加减
     *
     * 单独一条 SQL 而不是「读出来改再写回」：两个入库动作同时进同一批次时，
     * 后写的会覆盖前一个，批次合计直接少记一批 —— 而账实核对只报「对不上」，
     * 不会告诉你是谁在什么时候丢的。
     *
     * 扣减时带 quantity >= 扣减量 的条件：批次台账不允许出现负数，
     * 出现负数的唯一解释就是别处绕过这里改过库存。
     *
     * @return 影响行数，0 表示批次不足或行不存在
     */
    @Update("UPDATE stock_batch SET quantity = quantity + #{delta}, update_time = NOW() "
            + "WHERE id = #{id} AND deleted = 0 "
            + "AND (#{delta} >= 0 OR quantity + #{delta} >= 0)")
    int updateQuantityAtomic(@Param("id") Long id, @Param("delta") int delta);

}
