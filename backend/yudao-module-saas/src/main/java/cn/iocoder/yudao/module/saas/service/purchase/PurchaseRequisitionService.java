/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseRequisitionSaveReqVO;
import jakarta.validation.Valid;

/**
 * 要货单 Service
 *
 * 状态机：1 草稿 → 2 待审批 → 3 已通过 / 4 已驳回；3 已通过 → 5 已转采购。
 * 「已驳回」可以再次提交（改完之后），「已转采购」是终态 ——
 * 一张要货单转两次会产生两张内容一样的采购单，同一批需求被采购两遍。
 */
public interface PurchaseRequisitionService {

    Long createRequisition(@Valid PurchaseRequisitionSaveReqVO reqVO);

    void updateRequisition(@Valid PurchaseRequisitionSaveReqVO reqVO);

    void deleteRequisition(Long id);

    /** 草稿/已驳回 → 待审批 */
    void submitRequisition(Long id);

    /** 待审批 → 已通过，写入审批人与意见 */
    void approveRequisition(Long id, String opinion);

    /** 待审批 → 已驳回，必须给驳回原因 */
    void rejectRequisition(Long id, String opinion);

    /**
     * 已通过 → 已转采购，生成一张 pur_order 草稿
     *
     * @return 生成的采购单编号
     */
    Long convertToPurchaseOrder(Long id);

    PurchaseRequisitionRespVO getRequisition(Long id);

    PageResult<PurchaseRequisitionRespVO> getRequisitionPage(PurchaseRequisitionPageReqVO reqVO);

}
