/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import java.math.BigDecimal;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseOrderSaveReqVO;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

/**
 * 采购单 Service
 */
public interface PurchaseOrderService {

    Long createPurchaseOrder(@Valid PurchaseOrderSaveReqVO reqVO);

    /** 修改（仅草稿/待审核），明细整体替换 */
    void updatePurchaseOrder(@Valid PurchaseOrderSaveReqVO reqVO);

    /** 删除（仅草稿/待审核），明细物理删除 */
    void deletePurchaseOrder(Long id);

    /** 状态流转：草稿→待审核→已审核→已入库，任意状态可取消 */
    void updateOrderStatus(Long id, Integer status);

    /** 详情（含供应商名与明细） */
    PurchaseOrderRespVO getPurchaseOrder(Long id);

    PageResult<PurchaseOrderRespVO> getPurchaseOrderPage(PurchaseOrderPageReqVO reqVO);

    /**
     * 按状态统计数量与金额
     *
     * 返回固定 5 行（1~5），没有单据的状态也给 0，前端 4 张统计卡不用做空判断。
     * 每行结构：status(Integer) / count(Long) / amount(BigDecimal)
     */
    List<Map<String, Object>> getOrderStatistics();
}
