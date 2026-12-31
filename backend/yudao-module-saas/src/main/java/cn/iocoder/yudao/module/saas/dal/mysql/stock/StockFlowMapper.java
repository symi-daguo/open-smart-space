/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockFlowDO;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

@Mapper
public interface StockFlowMapper extends BaseMapperX<StockFlowDO> {

    /**
     * 流水分页
     *
     * 流水只增不改，查询按时间倒序：最新的一笔在最上面，
     * 仓管员刚操作完刷新就能看到自己那一笔，这是他们的核心确认动作。
     */
    default PageResult<StockFlowDO> selectPage(StockPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<StockFlowDO>()
                .eqIfPresent(StockFlowDO::getWarehouseId, reqVO.getWarehouseId())
                .eqIfPresent(StockFlowDO::getProductId, reqVO.getProductId())
                .eqIfPresent(StockFlowDO::getBizType, reqVO.getBizType())
                .eqIfPresent(StockFlowDO::getSourceType, reqVO.getSourceType())
                .likeIfPresent(StockFlowDO::getBizNo, reqVO.getBizNo())
                .eqIfPresent(StockFlowDO::getDirection, reqVO.getDirection())
                .betweenIfPresent(StockFlowDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(StockFlowDO::getId));
    }

    /**
     * 按「仓库 + 产品 + 批次」汇总流水数量（入库为正、出库为负）
     *
     * 为什么必须带批次：stock_balance 的唯一键是 (tenant_id, warehouse_id, product_id, batch_no)，
     * 只按「仓库 + 产品」汇总会把 A 批 + B 批加在一起，再拿去和单批次的余额行比，
     * 只要同一个产品有第二个批次就会显示成「差异」—— 那是假差异，比不做核对更糟。
     *
     * 用原生 SQL 而不是 MP wrapper：需要 GROUP BY + CASE 聚合，wrapper 表达不了；
     * tenant_id 由租户插件自动追加，这里不写。
     *
     * @param productIds 只算这几个产品（列表页用，避免每次翻页都扫全表流水）；传 null 表示全量（账实核对用）
     */
    @Select("<script>"
            + "SELECT warehouse_id, product_id, COALESCE(batch_no, '') AS batch_no, "
            + "SUM(CASE WHEN direction = 1 THEN quantity ELSE -quantity END) AS quantity "
            + "FROM stock_flow "
            + "<if test='productIds != null and productIds.size() > 0'>"
            + "WHERE product_id IN <foreach collection='productIds' item='pid' open='(' separator=',' close=')'>#{pid}</foreach> "
            + "</if>"
            + "GROUP BY warehouse_id, product_id, COALESCE(batch_no, '')"
            + "</script>")
    List<FlowQtySum> selectQtyByBalanceKey(@Param("productIds") Collection<Long> productIds);

    /** 流水汇总的一行（不是表，只是聚合结果） */
    @Data
    class FlowQtySum {
        private Long warehouseId;
        private Long productId;
        private String batchNo;
        private Integer quantity;
    }

}
