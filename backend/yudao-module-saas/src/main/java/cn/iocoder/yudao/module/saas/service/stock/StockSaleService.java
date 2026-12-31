/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSaleOrderSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockSnShipReqVO;

import java.util.List;

/**
 * 销售单 Service
 *
 * 状态机：1 草稿 → 2 待出库 → 3 已出库；1/2 → 4 已作废（3 是终态）。
 *
 * 为什么把「提交」和「出库」拆成两个动作：
 *   提交是店长确认「这单可以发」，出库是仓管真的把货搬出去。
 *   合成一步的话，业务员一点就把库存扣了，而仓库可能还没备货 —— 账面库存瞬间变成负数的来源。
 */
public interface StockSaleService {

    /** 1 草稿 */
    int STATUS_DRAFT = 1;
    /** 2 待出库 */
    int STATUS_PENDING_OUT = 2;
    /** 3 已出库 */
    int STATUS_OUT = 3;
    /** 4 已作废 */
    int STATUS_CANCELLED = 4;

    /** 新建销售单，返回单据编号 */
    Long createSaleOrder(StockSaleOrderSaveReqVO reqVO);

    /** 修改销售单（仅草稿可改，整单重写明细） */
    void updateSaleOrder(StockSaleOrderSaveReqVO reqVO);

    PageResult<StockSaleOrderRespVO> getSaleOrderPage(StockSaleOrderPageReqVO reqVO);

    /** 详情（含明细、产品名、该行已出库的 SN） */
    StockSaleOrderRespVO getSaleOrder(Long id);

    /** 提交：1 草稿 → 2 待出库 */
    void submitSaleOrder(Long id);

    /**
     * 出库：2 待出库 → 3 已出库，逐行调用 {@link StockService#stockOut}
     *
     * @param snItems 出库时扫的 SN，可为空（没有 SN 产品时前端不传）
     */
    void shipSaleOrder(Long id, List<StockSnShipReqVO> snItems);

    /** 作废：1/2 → 4 已作废；已出库不可作废 */
    void cancelSaleOrder(Long id, String reason);

}
