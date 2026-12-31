/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockCapitalRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockChangeReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockBalanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.stock.StockFlowDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface StockService {

    /** 单据类型：入库 */
    String BIZ_TYPE_IN = "IN";
    /** 单据类型：出库 */
    String BIZ_TYPE_OUT = "OUT";
    /** 单据类型：调拨（一次产生两条方向相反的流水） */
    String BIZ_TYPE_TRANSFER = "TRANSFER";
    /** 单据类型：领料（记到项目） */
    String BIZ_TYPE_PICKOUT = "PICKOUT";

    /** 流水方向：入库 */
    int DIRECTION_IN = 1;
    /** 流水方向：出库 */
    int DIRECTION_OUT = 2;

    /** 来源单据类型：采购入库 */
    int SOURCE_TYPE_PURCHASE = 1;
    /** 来源单据类型：项目领料 */
    int SOURCE_TYPE_PROJECT = 2;
    /** 来源单据类型：仓间调拨 */
    int SOURCE_TYPE_TRANSFER = 3;
    /** 来源单据类型：盘点调整 */
    int SOURCE_TYPE_STOCKTAKE = 4;
    /** 来源单据类型：其他（手工入出库、退货等） */
    int SOURCE_TYPE_OTHER = 5;
    /**
     * 来源单据类型：销售出库
     *
     * 销售单与项目出货单必须能分开筛：两者都是一次 OUT 流水，
     * 只靠 biz_type=OUT 看不出这批货是卖给了客户还是发到了工地，
     * 而毛利（销售收入 - 成本）与项目成本（只有成本）是两套完全不同的算法。
     * 项目出货复用 {@link #SOURCE_TYPE_PROJECT}（2），语义就是「记到项目」。
     */
    int SOURCE_TYPE_SALE = 6;

    PageResult<StockBalanceDO> getBalancePage(StockPageReqVO reqVO);

    PageResult<StockFlowDO> getFlowPage(StockPageReqVO reqVO);

    /** 低于预警线的库存行 */
    List<StockBalanceDO> getWarningList();

    /** 按产品汇总的库存资金占用 */
    List<StockCapitalRespVO> getCapitalOccupation();

    /** 全部库存余额行（账实核对用，单租户行数有限，不分页） */
    List<StockBalanceDO> getBalanceListAll();

    /**
     * 流水汇总：key 由 {@link #balanceKey} 生成，value = 入库数量 - 出库数量
     *
     * 账实核对的「实」以流水为准：「账」是 stock_balance 的 quantity，两者不一致就是有人绕过流水改过库存
     * （手工 SQL、导入、或者早期没有流水的历史数据）。
     */
    Map<String, Integer> getFlowQtyByBalanceKey(Collection<Long> productIds);

    /** 「仓库 + 产品 + 批次」的唯一键，与 uk_stock_balance 的维度一致 */
    static String balanceKey(Long warehouseId, Long productId, String batchNo) {
        return warehouseId + "|" + productId + "|" + (batchNo == null ? "" : batchNo);
    }

    void stockIn(@Valid StockChangeReqVO reqVO);

    void stockOut(@Valid StockChangeReqVO reqVO);

    void stockTransfer(@Valid StockChangeReqVO reqVO);

    void stockPickout(@Valid StockChangeReqVO reqVO);

    /**
     * 盘点差异调整：库存盘点的唯一落账入口
     *
     * 为什么不在 StockTakeServiceImpl 里直接改 stock_balance：
     *   全板块只有 {@code changeStock} 一条写库存的路径，它把「校验 + 原子加减 +
     *   算前后数量 + 写流水」四件事绑在一起。盘点如果另开一条 UPDATE，
     *   就会出现「余额变了但没有流水」的行 —— 账实核对（/balance/check）会把它
     *   报成「有人绕过接口改过库存」，而这正是盘点自己造成的。
     *
     * @param diffQty           差异数量：正数盘盈、负数盘亏；0 直接忽略
     * @param fallbackCostPrice 盘盈时的兜底成本（余额行已不存在时使用），可空
     * @param takeNo            盘点单号，写进流水的 biz_no，便于反查
     */
    void stockTakeAdjust(Long warehouseId, Long productId, String batchNo, int diffQty,
                         BigDecimal fallbackCostPrice, String takeNo, String remark);

    /**
     * 预占库存（locked_qty += quantity）
     *
     * 销售单/项目出货单提交待出库时调用；可用量不足抛业务异常，由调用方整单回滚。
     * 出库前必须先 {@link #unlockStock} 再 {@link #stockOut}：出库原子 SQL 的
     * 下限是 locked_qty，不先释放自己占的量会把本次出库误判成「库存不足」。
     */
    void lockStock(Long warehouseId, Long productId, String batchNo, int quantity);

    /** 释放预占（locked_qty -= quantity，最低到 0）；出库成功或单据取消时调用 */
    void unlockStock(Long warehouseId, Long productId, String batchNo, int quantity);

}
