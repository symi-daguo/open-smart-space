/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stock;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeQtySaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stock.vo.StockTakeSaveReqVO;

/**
 * 库存盘点 Service
 *
 * 状态机：1 草稿 → 2 盘点中 → 3 待审核 → 4 已审核；1/2/3 可作废（5）。
 * 每个动作一个方法，不做成 update-status?id=&status=：
 * 动作带来的字段回填不同（提交写 submit_time、审核写 auditor/audit_time 并落账），
 * 合并入口会把这些差异抹平成「改一个字段」，最终一定漏掉某一步。
 */
public interface StockTakeService {

    /** 1 草稿 */
    int STATUS_DRAFT = 1;
    /** 2 盘点中 */
    int STATUS_COUNTING = 2;
    /** 3 待审核 */
    int STATUS_PENDING_AUDIT = 3;
    /** 4 已审核 */
    int STATUS_APPROVED = 4;
    /** 5 已作废 */
    int STATUS_CANCELLED = 5;

    /**
     * 创建盘点单：按当前余额快照生成明细，状态 1 草稿
     *
     * @return 盘点单编号
     */
    Long createTake(StockTakeSaveReqVO reqVO);

    PageResult<StockTakeRespVO> getTakePage(StockTakePageReqVO reqVO);

    /** 详情（含明细与产品名） */
    StockTakeRespVO getTake(Long id);

    /** 批量录入实盘数量，并重算差异与合计；草稿会顺带进入「盘点中」 */
    void saveActualQty(StockTakeQtySaveReqVO reqVO);

    /** 提交审核：2 盘点中 → 3 待审核 */
    void submitTake(Long id);

    /** 审核通过：3 待审核 → 4 已审核，按差异逐行调用 StockService.stockTakeAdjust 落账 */
    void approveTake(Long id, String auditRemark);

    /** 作废：1/2/3 → 5 已作废 */
    void cancelTake(Long id, String reason);

}
