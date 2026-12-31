/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.WarehousePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

@Mapper
public interface WarehouseMapper extends BaseMapperX<WarehouseDO> {

    /**
     * 分页查询（v1.1.2 数据范围收束）。仓库表带 {@code dept_id}，按当前用户部门子树可见；
     * SELF 无归属人列，安全返回空集；{@code deptIds=null} 超管不限。
     */
    default PageResult<WarehouseDO> selectPage(WarehousePageReqVO reqVO,
                                               Collection<Long> deptIds, boolean selfOnly) {
        LambdaQueryWrapperX<WarehouseDO> wrapper = new LambdaQueryWrapperX<WarehouseDO>()
                .likeIfPresent(WarehouseDO::getName, reqVO.getName())
                .eqIfPresent(WarehouseDO::getStatus, reqVO.getStatus());
        applyScope(wrapper, deptIds, selfOnly);
        wrapper.orderByDesc(WarehouseDO::getIsDefault).orderByAsc(WarehouseDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 按名称查重（同一租户内名称唯一，由服务层保证） */
    default WarehouseDO selectByName(String name) {
        List<WarehouseDO> list = selectList(new LambdaQueryWrapperX<WarehouseDO>()
                .eq(WarehouseDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 全部可见仓库，默认仓排最前；按部门范围收束（v1.1.2） */
    default List<WarehouseDO> selectListOrdered(Collection<Long> deptIds, boolean selfOnly) {
        LambdaQueryWrapperX<WarehouseDO> wrapper = new LambdaQueryWrapperX<>();
        applyScope(wrapper, deptIds, selfOnly);
        wrapper.orderByDesc(WarehouseDO::getIsDefault).orderByAsc(WarehouseDO::getId);
        return selectList(wrapper);
    }

    /** 部门范围条件：SELF 无归属人列 → 1=0；deptIds=null 超管不限；空列表安全空集 */
    static void applyScope(LambdaQueryWrapperX<WarehouseDO> wrapper, Collection<Long> deptIds, boolean selfOnly) {
        if (selfOnly) {
            wrapper.apply("1 = 0");
            return;
        }
        if (deptIds == null) {
            return;
        }
        if (deptIds.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.in(WarehouseDO::getDeptId, deptIds);
    }

    /**
     * 取本租户的默认仓，没有就返回 null
     *
     * 采购入库时如果采购单没指定仓库，就落到默认仓 —— 这是最符合直觉的兜底：
     * 「货到了没写放哪个仓」应该进总仓，而不是报错让人先去建仓。
     * 写成 selectList + LIMIT 1 而不是 selectOne，原因同 StockBalanceMapper.selectByUnique：
     * MP 3.5 的 selectOne 走 selectCursor，PG 下偶发 statement 已关闭。
     */
    default WarehouseDO selectDefault() {
        List<WarehouseDO> list = selectList(new LambdaQueryWrapperX<WarehouseDO>()
                .eq(WarehouseDO::getIsDefault, Boolean.TRUE)
                .orderByAsc(WarehouseDO::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 把本租户所有仓库的默认标记清掉
     *
     * 「设默认」必须是原子的两步：先全清、再置一。
     * 否则会出现两个默认仓，前端下拉框永远选到不同的那个，库存流水就对不上。
     */
    // is_default 是 PG boolean 列，必须用 FALSE/TRUE。
    // 写成 = 0 / = 1 会报 operator does not exist: boolean = integer。
    @Update("UPDATE stock_warehouse SET is_default = FALSE, update_time = NOW() "
            + "WHERE deleted = 0 AND is_default = TRUE")
    int clearDefault();

}
