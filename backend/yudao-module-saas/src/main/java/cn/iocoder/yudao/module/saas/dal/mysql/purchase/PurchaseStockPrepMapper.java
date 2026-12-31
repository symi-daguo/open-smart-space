/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.purchase.PurchaseStockPrepDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.springframework.util.StringUtils;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;

import java.util.List;

@Mapper
public interface PurchaseStockPrepMapper extends BaseMapperX<PurchaseStockPrepDO> {

    default PageResult<PurchaseStockPrepDO> selectPage(PurchaseStockPrepPageReqVO reqVO) {
        LambdaQueryWrapperX<PurchaseStockPrepDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.likeIfPresent(PurchaseStockPrepDO::getPrepNo,
                        StringUtils.hasText(reqVO.getPrepNo()) ? reqVO.getPrepNo().trim() : null)
                .eqIfPresent(PurchaseStockPrepDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(PurchaseStockPrepDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(PurchaseStockPrepDO::getCreateTime,
                        reqVO.getCreateTimeBegin(), reqVO.getCreateTimeEnd());
        // 部门范围：本部门 + 所有下级（组织树）
        DeptScopeUtils.applyDeptScope(wrapper, PurchaseStockPrepDO::getDeptId, reqVO.getDeptId());
        wrapper.orderByDesc(PurchaseStockPrepDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 取当天已用的最大单号；兜底靠 uk_pur_stock_prep_no + Service 短事务重试 */
    default PurchaseStockPrepDO selectLastByPrepNoPrefix(String prefix) {
        LambdaQueryWrapperX<PurchaseStockPrepDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(PurchaseStockPrepDO::getId, PurchaseStockPrepDO::getPrepNo);
        wrapper.likeRight(PurchaseStockPrepDO::getPrepNo, prefix);
        wrapper.orderByDesc(PurchaseStockPrepDO::getPrepNo);
        wrapper.last("LIMIT 1 FOR UPDATE");
        List<PurchaseStockPrepDO> list = selectList(wrapper);
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 条件改状态：并发闸门
     *
     * 「标记入库」与「作废」并发时，先判断再盲写会出现
     * 「货已进仓、流水已写、单据却显示已作废」这种无法回退的状态。
     * 判断进 WHERE，后到的那个影响 0 行，调用方放弃本次操作。
     */
    @Update("UPDATE pur_stock_prep SET status = #{to}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{from} AND deleted = 0")
    int updateStatusIfMatch(@Param("id") Long id, @Param("from") int from, @Param("to") int to);

}
