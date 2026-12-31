/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface StockBalanceMapper extends BaseMapperX<StockBalanceDO> {

    default PageResult<StockBalanceDO> selectPage(StockPageReqVO reqVO) {
        LambdaQueryWrapperX<StockBalanceDO> wrapper = new LambdaQueryWrapperX<StockBalanceDO>()
                .eqIfPresent(StockBalanceDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(StockBalanceDO::getProductId, reqVO.getProductId())
                .likeIfPresent(StockBalanceDO::getBatchNo, reqVO.getBatchNo());
        if (Boolean.TRUE.equals(reqVO.getWarningOnly())) {
            wrapper.apply("quantity < alarm_qty");
        }
        wrapper.orderByAsc(StockBalanceDO::getProductId).orderByAsc(StockBalanceDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /**
     * 按「仓库 + 产品 + 批次」查唯一行
     *
     * 这里刻意不用 selectOne(wrapper)：MP 3.5.17 的 selectOne 走 selectCursor，
     * PG 下会偶发 "这个 statement 已经被关闭"。用 selectList + LIMIT 1 绕开。
     */
    default StockBalanceDO selectByUnique(Long warehouseId, Long productId, String batchNo) {
        LambdaQueryWrapperX<StockBalanceDO> wrapper = new LambdaQueryWrapperX<StockBalanceDO>()
                .eq(StockBalanceDO::getWarehouseId, warehouseId)
                .eq(StockBalanceDO::getProductId, productId);
        if (batchNo == null || batchNo.isBlank()) {
            wrapper.isNull(StockBalanceDO::getBatchNo);
        } else {
            wrapper.eq(StockBalanceDO::getBatchNo, batchNo);
        }
        wrapper.last("LIMIT 1");
        List<StockBalanceDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 预警行：数量低于预警线，缺口大的排前面 */
    default List<StockBalanceDO> selectWarningList() {
        return selectList(new LambdaQueryWrapperX<StockBalanceDO>()
                .apply("quantity < alarm_qty")
                .orderByAsc(StockBalanceDO::getProductId));
    }

    /** 全量余额行，用于资金占用汇总（单租户库存行数有限，不分页直接算） */
    default List<StockBalanceDO> selectListAll() {
        return selectList(new LambdaQueryWrapperX<StockBalanceDO>()
                .orderByAsc(StockBalanceDO::getProductId));
    }

    /** 仓库下还有多少行有货，用于删除仓库前的前置校验 */
    default Long selectCountInStock(Long warehouseId) {
        return selectCount(new LambdaQueryWrapperX<StockBalanceDO>()
                .eq(StockBalanceDO::getWarehouseId, warehouseId)
                .ne(StockBalanceDO::getQuantity, 0));
    }

    /**
     * 库存原子加减 + 原子加权平均成本（并发安全的核心）
     *
     * 为什么不用「先查再 updateById」：
     *   两个出库请求同时读到 quantity=5，各自算出 5-3=2 再写回，结果 5 件货出库 6 件。
     * 为什么成本也要压进这条 SQL：
     *   原来的做法是「原子加数量 → 读回来 → Java 里算加权 → updateCostPrice 覆盖」，
     *   两笔入库并发时（A 0→10@100，B 的快照更早读到 cost=0）B 会算出 (10*0+10*200)/20=100，
     *   正确值是 150 —— 成本被永久压低，资金占用、毛利、统计全错，事后无法对账。
     *   把成本也放进同一条 UPDATE，DB 在一次语句里用**更新前的值**算，天然正确
     *   （SQL 里 SET 右侧引用的都是旧值，这是 PG 的标准行为）。
     *
     * 成本公式：新成本 = (原数量 * 原成本 + 本次数量 * 本次成本) / (原数量 + 本次数量)
     *   * delta <= 0（出库/领料/调拨出）：成本不动，否则出一次货毛利就变了；
     *   * 原数量 <= 0：直接取本次成本，避免除以 0、也避免把历史脏成本带进来；
     *   * 否则按加权平均，保留 4 位（列是 NUMERIC(12,2)，落库时 PG 再四舍五入到 2 位）。
     *
     * @param delta     正数入库、负数出库
     * @param deltaCost 本次入库单价；出库传 0（CASE 第一个分支就短路，0 不会被用上）
     * @return 影响行数。0 表示没这行 / 库存不足 / 并发冲突，调用方据此抛业务异常
     */
    @Update("UPDATE stock_balance SET quantity = quantity + #{delta}, "
            + "cost_price = CASE "
            + "  WHEN #{delta} <= 0 THEN cost_price "
            + "  WHEN quantity <= 0 THEN #{deltaCost} "
            + "  WHEN quantity + #{delta} <= 0 THEN cost_price "
            + "  ELSE ROUND((COALESCE(quantity * cost_price, 0) + (#{delta} * #{deltaCost})) "
            + "             / (quantity + #{delta}), 4) "
            + "END, "
            + "update_time = NOW() "
            + "WHERE id = #{id} AND deleted = 0 "
            + "AND quantity + #{delta} >= CASE WHEN #{delta} < 0 THEN locked_qty ELSE 0 END")
    int updateQuantityAtomic(@Param("id") Long id, @Param("delta") int delta,
                             @Param("deltaCost") BigDecimal deltaCost);

    /**
     * 建余额行：并发安全版
     *
     * 为什么不用 catch DuplicateKeyException 再回查：
     *   PG 里一条语句报错后**整个事务已中止**，catch 块里的回查自己会抛
     *   "current transaction is aborted" —— 「唯一索引兜底」等于没兜住，
     *   开业当天两个人对新 SKU 同时入第一笔货就随机 500，报错栈还看不出是并发。
     * ON CONFLICT DO NOTHING 命中 uk_stock_balance（部分唯一索引，含 COALESCE(batch_no,'')），
     * 冲突时安静地影响 0 行，事务继续可用，调用方随后无条件回查就能拿到对方建好的那行。
     *
     * 注意：不写 tenant_id —— 租户插件会自己补这一列，手写会变成重复列。
     */
    @Insert("INSERT INTO stock_balance "
            + "(id, warehouse_id, product_id, batch_no, quantity, locked_qty, cost_price, "
            + " alarm_qty, prepare_qty, update_time, deleted) "
            + "VALUES (#{id}, #{warehouseId}, #{productId}, #{batchNo}, #{quantity}, #{lockedQty}, "
            + "        #{costPrice}, #{alarmQty}, #{prepareQty}, NOW(), 0) "
            + "ON CONFLICT DO NOTHING")
    int insertIgnoreConflict(StockBalanceDO balance);

    /**
     * 预占库存：locked_qty += qty，条件是「可用量够」。
     *
     * 判断与写入在同一条 UPDATE 里，避免两个待出库单同时读到同一份可用量后各占一遍。
     *
     * @return 影响行数，0 表示行不存在或 availableQty < qty
     */
    @Update("UPDATE stock_balance SET locked_qty = locked_qty + #{qty}, update_time = NOW() "
            + "WHERE warehouse_id = #{warehouseId} AND product_id = #{productId} "
            + "AND COALESCE(batch_no, '') = COALESCE(#{batchNo}, '') AND deleted = 0 "
            + "AND quantity - locked_qty >= #{qty}")
    int lockQuantityAtomic(@Param("warehouseId") Long warehouseId, @Param("productId") Long productId,
                           @Param("batchNo") String batchNo, @Param("qty") int qty);

    /** 释放预占：locked_qty 不允许被减成负数（历史单可能从未预占过） */
    @Update("UPDATE stock_balance SET locked_qty = GREATEST(locked_qty - #{qty}, 0), update_time = NOW() "
            + "WHERE warehouse_id = #{warehouseId} AND product_id = #{productId} "
            + "AND COALESCE(batch_no, '') = COALESCE(#{batchNo}, '') AND deleted = 0")
    int unlockQuantityAtomic(@Param("warehouseId") Long warehouseId, @Param("productId") Long productId,
                             @Param("batchNo") String batchNo, @Param("qty") int qty);

}
