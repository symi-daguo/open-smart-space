/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockSaleOrderDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 销售单 Mapper
 *
 * tenant_id 由 TenantDatabaseInterceptor 自动追加，这里不写；
 * 所有条件下推到 SQL，不在应用层过滤。
 */
@Mapper
public interface StockSaleOrderMapper extends BaseMapperX<StockSaleOrderDO> {

    /**
     * 分页查询（v1.1.2 数据范围收束）。
     *
     * <p>销售单自身无 dept_id 列，按业务锚点收束：客户所属门店 OR 仓库所属门店；
     * SELF 按业务员 {@code salesman_id} 收窄。{@code deptIds=null} 表示超管不限；
     * 空列表表示范围为空，安全返回空集（{@code 1 = 0}），不出空 IN 列表。</p>
     */
    default PageResult<StockSaleOrderDO> selectPage(StockSaleOrderPageReqVO reqVO,
                                                    Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        LambdaQueryWrapperX<StockSaleOrderDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(StockSaleOrderDO::getOrderNo,
                        StringUtils.hasText(reqVO.getOrderNo()) ? reqVO.getOrderNo().trim() : null)
                .eqIfPresent(StockSaleOrderDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(StockSaleOrderDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(StockSaleOrderDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(StockSaleOrderDO::getCreateTime, reqVO.getCreateTime());
        applyAnchorDeptScope(wrapper, deptIds, ownerId, selfOnly);
        // 单号自带日期，按 id 倒序等价于按创建时间倒序，还能走主键
        wrapper.orderByDesc(StockSaleOrderDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 锚点（客户 / 仓库）部门范围条件；SELF 按归属人收窄 */
    static void applyAnchorDeptScope(LambdaQueryWrapperX<StockSaleOrderDO> wrapper,
                                     Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        if (selfOnly) {
            wrapper.eq(StockSaleOrderDO::getSalesmanId, ownerId);
            return;
        }
        if (deptIds == null) {
            return; // 超管：不限部门
        }
        if (deptIds.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        String in = deptIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        wrapper.and(q -> q.apply("customer_id IN (SELECT id FROM crm_customer WHERE deleted = 0 AND dept_id IN (" + in + "))")
                .or().apply("warehouse_id IN (SELECT id FROM stock_warehouse WHERE deleted = 0 AND dept_id IN (" + in + "))"));
    }

    /**
     * 取当天已用的最大单号（生成下一个序号）
     *
     * 前缀匹配 + 倒序 + LIMIT 1，不数总行数（历史单越多越容易撞号）。
     * FOR UPDATE 只锁得住已提交的当天最后一行，挡不住两个事务互相看不见对方未提交的新行，
     * 真正兜底的是 uk_stock_sale_order_no 唯一索引 + Service 里的短事务重试。
     */
    default StockSaleOrderDO selectLastByOrderNoPrefix(String prefix) {
        LambdaQueryWrapperX<StockSaleOrderDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(StockSaleOrderDO::getId, StockSaleOrderDO::getOrderNo);
        wrapper.likeRight(StockSaleOrderDO::getOrderNo, prefix);
        wrapper.orderByDesc(StockSaleOrderDO::getOrderNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<StockSaleOrderDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 条件改状态：只有当前状态等于 from 才改成 to
     *
     * 出库的并发闸门（照抄 {@link cn.iocoder.yudao.module.saas.dal.mysql.purchase.PurchaseOrderMapper#updateStatusIfMatch}）。
     * 「先 select 判状态、再 updateById 盲写」在两人同时点出库时都读到「待出库」、
     * 都通过 Java 校验，然后各自扣一遍库存，单据状态只落一次 —— 库存少两批，账上只出一批。
     * 把判断塞进 UPDATE 的 WHERE 里，后到的那笔重新求值时 status 已是「已出库」，影响 0 行。
     *
     * @return 影响行数。0 表示状态已被别人改过，调用方必须放弃本次出库
     */
    @Update("UPDATE stock_sale_order SET status = #{to}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{from} AND deleted = 0")
    int updateStatusIfMatch(@Param("id") Long id, @Param("from") int from, @Param("to") int to);

}
