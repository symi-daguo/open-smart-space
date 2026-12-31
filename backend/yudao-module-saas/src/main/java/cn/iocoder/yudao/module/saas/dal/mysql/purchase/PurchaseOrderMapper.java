/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseOrderDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface PurchaseOrderMapper extends BaseMapperX<PurchaseOrderDO> {

    default PageResult<PurchaseOrderDO> selectPage(PurchaseOrderPageReqVO reqVO) {
        LambdaQueryWrapperX<PurchaseOrderDO> wrapper = new LambdaQueryWrapperX<PurchaseOrderDO>()
                .likeIfPresent(PurchaseOrderDO::getOrderNo, reqVO.getOrderNo())
                .eqIfPresent(PurchaseOrderDO::getSupplierId, reqVO.getSupplierId())
                .eqIfPresent(PurchaseOrderDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(PurchaseOrderDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(PurchaseOrderDO::getCreateTime, reqVO.getCreateTimeBegin(), reqVO.getCreateTimeEnd());
        // 部门范围：本部门 + 所有下级（组织树），统一由 DeptScopeUtils 展开
        DeptScopeUtils.applyDeptScope(wrapper, PurchaseOrderDO::getDeptId, reqVO.getDeptId());
        wrapper.orderByDesc(PurchaseOrderDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 统计用：只取状态与金额两列，聚合在 Service 里做，避免 group by 拼 SQL */
    default List<PurchaseOrderDO> selectListForStatistics(Long scopeDeptId) {
        LambdaQueryWrapperX<PurchaseOrderDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(PurchaseOrderDO::getStatus, PurchaseOrderDO::getTotalAmount);
        // 与列表页同一套部门口径：不按部门收束的话，门店店长能看到全租户金额汇总
        DeptScopeUtils.applyDeptScope(wrapper, PurchaseOrderDO::getDeptId, scopeDeptId);
        return selectList(wrapper);
    }

    /**
     * 取当天已用的最大单号（用于生成下一个序号）
     *
     * 走 orderNo 前缀匹配 + 倒序 + LIMIT 1，不依赖总行数，
     * 否则历史单越多序号越容易重复。
     */
    default PurchaseOrderDO selectLastByOrderNoPrefix(String prefix) {
        List<PurchaseOrderDO> list = selectList(new LambdaQueryWrapperX<PurchaseOrderDO>()
                .select(PurchaseOrderDO::getId, PurchaseOrderDO::getOrderNo)
                .likeRight(PurchaseOrderDO::getOrderNo, prefix)
                .orderByDesc(PurchaseOrderDO::getOrderNo)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 供应商被引用次数：有单就不许删，只能停用 */
    default Long selectCountBySupplierId(Long supplierId) {
        return selectCount(PurchaseOrderDO::getSupplierId, supplierId);
    }

    /**
     * 条件改状态：只有当前状态等于 from 才改成 to
     *
     * 这是「标记入库」的并发闸门。写成「先 select 判断再 updateById」的话，
     * 两个并发请求都读到 status=3、都通过判断、都去写库存 —— 库存加两倍。
     * 把判断塞进 UPDATE 的 WHERE 里，由 PG 的行锁保证串行：
     * 后到的那个等到对方提交，重新求值 WHERE 时 status 已经是 4，影响 0 行。
     *
     * @return 影响行数。0 表示状态已被别人改过，调用方必须据此放弃本次操作
     */
    @Update("UPDATE pur_order SET status = #{to}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{from} AND deleted = 0")
    int updateStatusIfMatch(@Param("id") Long id, @Param("from") int from, @Param("to") int to);

    /**
     * 回写表头已收数量汇总（= 明细 received_qty 之和），并在仓库缺失时补入库仓。
     *
     * 只动 received_qty / warehouse_id，不碰 status：状态流转仍由 {@link #updateStatusIfMatch}
     * 条件更新抢位，避免盲写在并发下覆盖别人刚推进的状态。warehouseId 为 null 时保留原仓库。
     */
    @Update("UPDATE pur_order SET received_qty = #{receivedQty}, "
            + "warehouse_id = COALESCE(#{warehouseId}, warehouse_id), update_time = NOW() "
            + "WHERE id = #{id} AND deleted = 0")
    int updateReceiptSummary(@Param("id") Long id, @Param("receivedQty") int receivedQty,
                             @Param("warehouseId") Long warehouseId);
}
