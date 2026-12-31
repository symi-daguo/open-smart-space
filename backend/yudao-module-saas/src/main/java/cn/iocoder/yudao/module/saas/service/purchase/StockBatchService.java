/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchFefoSuggestRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchOutboundReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.StockBatchSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import jakarta.validation.Valid;

import java.math.BigDecimal;

/**
 * 批次管理 Service
 *
 * 边界很明确：
 *   - 库存余额（stock_balance）**只**由 StockService.changeStock 写，本 Service 绝不直接改；
 *   - 批次台账（stock_batch）由本 Service 维护，它是「批次视角的镜像账」；
 *   - 两者的数量合计必须相等，对不上就是账实问题，由 {@link #checkConsistency()} 报出来。
 *
 * 本 Service 里凡是「入库 / 出库」的方法，都是「先动库存、再动批次」，且同一事务：
 * 反过来的话，批次先加成功、库存加失败，就会留下一个「有货但库存没有」的幽灵批次。
 */
public interface StockBatchService {

    /** 登记批次；stockInQty > 0 时同时真实入库 */
    Long register(@Valid StockBatchSaveReqVO reqVO);

    PageResult<StockBatchRespVO> getBatchPage(StockBatchPageReqVO reqVO);

    /**
     * FEFO 出库建议：按有效期升序给出「该从哪几批出多少」
     *
     * 只算不写。具体扣哪批允许人工调整后走 {@link #outboundByBatch}。
     */
    StockBatchFefoSuggestRespVO suggestFefo(Long warehouseId, Long productId, Integer quantity);

    /** 按人工确认后的批次清单出库（逐批调 StockService.stockOut） */
    void outboundByBatch(@Valid StockBatchOutboundReqVO reqVO);

    /** 批次合计 vs 库存余额合计，逐产品比对 */
    StockBatchCheckRespVO checkConsistency();

    /**
     * 供其它入库单据调用：登记或累加批次台账（**不动库存**）
     *
     * 库存由调用方通过 StockService.stockIn 写好，本方法只补批次这一侧的账。
     * 调用方必须在同一事务里先调 stockIn 再调本方法，否则会出现「批次有货、库存没有」。
     */
    void recordInbound(Long warehouseId, Long productId, String batchNo, int quantity,
                       BigDecimal costPrice, Long supplierId, String sourceNo);

    /** 供其它出库单据调用：按仓库 + 批次扣减台账（不动库存） */
    void recordOutbound(Long warehouseId, Long productId, String batchNo, int quantity);

    /**
     * 入库前校验批次号
     *
     * 产品 enableBatch=true 而批次号为空 → 直接拒绝。
     * 不拦的后果：同产品的两批货在库存里合成一行，有效期永远追不回来，
     * prd_product.enable_batch 就成了一个没有任何作用的开关。
     */
    void validateBatchNo(ProductDO product, String batchNo);

}
