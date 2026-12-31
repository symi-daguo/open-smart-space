/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.purchase.vo.PurchaseContractSaveReqVO;
import jakarta.validation.Valid;

import java.math.BigDecimal;

/**
 * 采购合同 Service
 *
 * 状态机：1 草稿 → 2 生效 → 3 已完结 / 4 已终止；草稿也可直接终止。
 * 一张合同可关联多张采购单，累计金额不得超过合同金额。
 *
 * 金额有三条口径，别混：
 *   amount      合同额度上限（人工填）
 *   usedAmount  已关联采购单金额合计（Service 重算，不含已取消的采购单）
 *   remain      amount - usedAmount（响应里算给前端看，不落库）
 */
public interface PurchaseContractService {

    Long createContract(@Valid PurchaseContractSaveReqVO reqVO);

    /** 只有草稿可改；金额改动请走 {@link #changeAmount}（要留痕） */
    void updateContract(@Valid PurchaseContractSaveReqVO reqVO);

    void deleteContract(Long id);

    /** 草稿 → 生效 */
    void effectContract(Long id);

    /** 生效 → 已完结 */
    void finishContract(Long id);

    /** 草稿/生效 → 已终止 */
    void terminateContract(Long id, String reason);

    /** 变更合同金额，写入审批日志（改动前后额度都记） */
    void changeAmount(Long id, BigDecimal amount, String reason);

    /** 关联采购单；累计金额超出合同额度会拦截 */
    void linkOrder(Long id, Long orderId);

    /** 解绑采购单（只允许解绑本合同的单） */
    void unlinkOrder(Long id, Long orderId);

    PurchaseContractRespVO getContract(Long id);

    PageResult<PurchaseContractRespVO> getContractPage(PurchaseContractPageReqVO reqVO);

}
