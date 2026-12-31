/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanReceiveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanSummaryRespVO;

public interface ReceivablePlanService {

    /** 新建应收节点 */
    Long createPlan(ReceivablePlanSaveReqVO reqVO);

    /** 修改应收节点（仅待收 / 部分收款） */
    void updatePlan(ReceivablePlanSaveReqVO reqVO);

    /** 收款登记：累加已收金额，更新状态与收款时间 */
    void registerReceive(ReceivablePlanReceiveReqVO reqVO);

    /** 作废节点（仅未产生收款记录） */
    void cancelPlan(Long id);

    /** 逻辑删除节点（仅待收未收款或已作废） */
    void deletePlan(Long id);

    /** 详情（含派生字段：未收余额 / 逾期 / 账龄桶） */
    ReceivablePlanRespVO getPlan(Long id);

    PageResult<ReceivablePlanRespVO> getPlanPage(ReceivablePlanPageReqVO reqVO);

    /** 顶部汇总 + 账龄分布，可按项目 / 客户过滤 */
    ReceivablePlanSummaryRespVO getSummary(Long projectId, Long customerId);
}
