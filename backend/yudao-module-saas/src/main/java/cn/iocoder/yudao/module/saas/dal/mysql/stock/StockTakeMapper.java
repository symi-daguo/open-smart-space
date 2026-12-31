/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockTakeDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Mapper
public interface StockTakeMapper extends BaseMapperX<StockTakeDO> {

    /**
     * 分页查询（v1.1.2 数据范围收束）。
     *
     * <p>盘点单自身无 dept_id 列，按所属仓库锚点收束；SELF 按经办人 {@code operator_id} 收窄。
     * {@code deptIds=null} 超管不限；空列表安全返回空集。</p>
     */
    default PageResult<StockTakeDO> selectPage(StockTakePageReqVO reqVO,
                                               Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        LambdaQueryWrapperX<StockTakeDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(StockTakeDO::getTakeNo,
                        StringUtils.hasText(reqVO.getTakeNo()) ? reqVO.getTakeNo().trim() : null)
                .eqIfPresent(StockTakeDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(StockTakeDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(StockTakeDO::getCreateTime, reqVO.getCreateTime());
        applyAnchorDeptScope(wrapper, deptIds, ownerId, selfOnly);
        // 单号里带日期，按 id 倒序等价于按创建时间倒序，且走主键、不用给 create_time 建索引
        wrapper.orderByDesc(StockTakeDO::getId);
        return selectPage(reqVO, wrapper);
    }

    static void applyAnchorDeptScope(LambdaQueryWrapperX<StockTakeDO> wrapper,
                                     Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        if (selfOnly) {
            wrapper.eq(StockTakeDO::getOperatorId, ownerId);
            return;
        }
        if (deptIds == null) {
            return;
        }
        if (deptIds.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        String in = deptIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        wrapper.apply("warehouse_id IN (SELECT id FROM stock_warehouse WHERE deleted = 0 AND dept_id IN (" + in + "))");
    }

    /**
     * 取当天已用的最大单号（生成下一个序号）
     *
     * 与 AftersaleMapper.selectLastByTicketNoPrefix 同一套写法：
     * 前缀匹配 + 倒序 + LIMIT 1，不数总行数（历史单越多越容易撞号）。
     * FOR UPDATE 只锁得住「已提交的当天最后一行」，挡不住两个事务互相看不见对方未提交的新行，
     * 真正兜底的是 uk_stock_take_no 唯一索引 + Service 里的短事务重试。
     */
    default StockTakeDO selectLastByTakeNoPrefix(String prefix) {
        LambdaQueryWrapperX<StockTakeDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(StockTakeDO::getId, StockTakeDO::getTakeNo);
        wrapper.likeRight(StockTakeDO::getTakeNo, prefix);
        wrapper.orderByDesc(StockTakeDO::getTakeNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<StockTakeDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 条件改状态：只有当前状态等于 from 才改成 to
     *
     * 审核落账的并发闸门（语义同 {@code PurchaseOrderMapper#updateStatusIfMatch}）。
     * 审核会按差异逐行调库存，两个人同时点「审核」时，Java 里的状态判断
     * 会让两笔都通过、差异各落一遍账，盘点单却只记一次审核。
     */
    @Update("UPDATE stock_take SET status = #{to}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{from} AND deleted = 0")
    int updateStatusIfMatch(@Param("id") Long id, @Param("from") int from, @Param("to") int to);

    /**
     * 按 id 加行锁读取盘点单
     *
     * 录入实盘与审核是两个独立事务：录入侧先读到「盘点中」再逐行写明细，
     * 审核侧同时把状态改成已审核并读明细落账 —— 审核读到的可能是一半旧值，
     * 落账差异按半截数据算，盘完账还是错的。
     * 两侧在事务开头都锁同一行（SELECT ... FOR UPDATE），后到的一方会等前者提交，
     * 再根据最新状态决定继续还是报「状态已变更」，保证审核读到的是最终明细。
     */
    default StockTakeDO selectByIdForUpdate(Long id) {
        if (id == null) {
            return null;
        }
        List<StockTakeDO> list = selectList(new LambdaQueryWrapperX<StockTakeDO>()
                .eq(StockTakeDO::getId, id)
                .last("FOR UPDATE"));
        return list.isEmpty() ? null : list.get(0);
    }

}
