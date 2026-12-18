package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.WarehousePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.WarehouseDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface WarehouseMapper extends BaseMapperX<WarehouseDO> {

    default PageResult<WarehouseDO> selectPage(WarehousePageReqVO reqVO) {
        LambdaQueryWrapperX<WarehouseDO> wrapper = new LambdaQueryWrapperX<WarehouseDO>()
                .likeIfPresent(WarehouseDO::getName, reqVO.getName())
                .eqIfPresent(WarehouseDO::getStatus, reqVO.getStatus());
        // 仓库**不做**部门数据范围收束，只把 deptId 当普通查询条件。
        //
        // 为什么仓库是例外：仓库是公司级物理资产，一个门店会到别的门店的仓调货，
        // 也会往总部仓入库。按「本部门 + 下级」单向收束后，挂在总部的仓
        // 子部门一律看不到（实测长沙分公司看到 0 个仓），开单时一个仓都选不了，
        // 比越权更严重 —— 功能直接不可用。
        // 「防止入错仓」改为前端提示仓库归属门店，不在 SQL 层硬拦。
        wrapper.eqIfPresent(WarehouseDO::getDeptId, reqVO.getDeptId());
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

    /** 全部仓库，默认仓排最前（**不收束**：见 selectPage 里对仓库例外的说明） */
    default List<WarehouseDO> selectListOrdered() {
        LambdaQueryWrapperX<WarehouseDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.orderByDesc(WarehouseDO::getIsDefault).orderByAsc(WarehouseDO::getId);
        return selectList(wrapper);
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
