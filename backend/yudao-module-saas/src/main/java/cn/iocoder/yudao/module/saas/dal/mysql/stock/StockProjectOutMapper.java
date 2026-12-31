/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockProjectOutPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockProjectOutDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Mapper
public interface StockProjectOutMapper extends BaseMapperX<StockProjectOutDO> {

    /**
     * 分页查询（v1.1.2 数据范围收束）。
     *
     * <p>出货单自身无 dept_id 列，按锚点收束：关联项目所属门店 OR 仓库所属门店；
     * SELF 按经办人 {@code out_operator_id} 收窄。{@code deptIds=null} 超管不限；
     * 空列表安全返回空集。</p>
     */
    default PageResult<StockProjectOutDO> selectPage(StockProjectOutPageReqVO reqVO,
                                                     Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        LambdaQueryWrapperX<StockProjectOutDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(StockProjectOutDO::getOutNo,
                        StringUtils.hasText(reqVO.getOutNo()) ? reqVO.getOutNo().trim() : null)
                .eqIfPresent(StockProjectOutDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(StockProjectOutDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(StockProjectOutDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(StockProjectOutDO::getCreateTime, reqVO.getCreateTime());
        applyAnchorDeptScope(wrapper, deptIds, ownerId, selfOnly);
        wrapper.orderByDesc(StockProjectOutDO::getId);
        return selectPage(reqVO, wrapper);
    }

    static void applyAnchorDeptScope(LambdaQueryWrapperX<StockProjectOutDO> wrapper,
                                     Collection<Long> deptIds, Long ownerId, boolean selfOnly) {
        if (selfOnly) {
            wrapper.eq(StockProjectOutDO::getOutOperatorId, ownerId);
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
        wrapper.and(q -> q.apply("project_id IN (SELECT id FROM prj_project WHERE deleted = 0 AND dept_id IN (" + in + "))")
                .or().apply("warehouse_id IN (SELECT id FROM stock_warehouse WHERE deleted = 0 AND dept_id IN (" + in + "))"));
    }

    /** 取当天已用的最大出货单号；唯一索引 uk_stock_project_out_no 才是最终保证 */
    default StockProjectOutDO selectLastByOutNoPrefix(String prefix) {
        LambdaQueryWrapperX<StockProjectOutDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(StockProjectOutDO::getId, StockProjectOutDO::getOutNo);
        wrapper.likeRight(StockProjectOutDO::getOutNo, prefix);
        wrapper.orderByDesc(StockProjectOutDO::getOutNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<StockProjectOutDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 条件改状态：只有当前状态等于 from 才改成 to
     *
     * 出货的并发闸门，语义与 {@code PurchaseOrderMapper#updateStatusIfMatch} 一致：
     * 两人同时点出货时，Java 里的状态判断会双双通过、各扣一遍库存，
     * 这里把判断下沉到 SQL，后到的那笔影响 0 行，由调用方放弃本次出货。
     */
    @Update("UPDATE stock_project_out SET status = #{to}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{from} AND deleted = 0")
    int updateStatusIfMatch(@Param("id") Long id, @Param("from") int from, @Param("to") int to);

}
