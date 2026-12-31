/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseStockPrepSaveReqVO;
import jakarta.validation.Valid;

/**
 * 备货单 Service
 *
 * 状态机：1 草稿 → 2 备货中 → 3 已入库；1/2 → 4 已作废。
 * 「已入库」是终态：那一刻库存已真实增加、流水已写，作废只会留下查不到单据的库存变动。
 */
public interface PurchaseStockPrepService {

    Long createPrep(@Valid PurchaseStockPrepSaveReqVO reqVO);

    void updatePrep(@Valid PurchaseStockPrepSaveReqVO reqVO);

    void deletePrep(Long id);

    /** 草稿 → 备货中 */
    void startPrep(Long id);

    /**
     * 备货中 → 已入库
     *
     * 按明细逐行调用 StockService.stockIn（内部即 changeStock：校验 + 原子加减 + 流水），
     * 并回写 received_qty；批次台账同步累加。全部在同一事务里，失败整体回滚。
     */
    void instockPrep(Long id);

    /** 草稿/备货中 → 已作废（已入库不可作废） */
    void cancelPrep(Long id, String reason);

    PurchaseStockPrepRespVO getPrep(Long id);

    PageResult<PurchaseStockPrepRespVO> getPrepPage(PurchaseStockPrepPageReqVO reqVO);

}
