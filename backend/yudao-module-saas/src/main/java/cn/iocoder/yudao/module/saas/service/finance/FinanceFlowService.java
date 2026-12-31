/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceFlowPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceFlowDO;

/**
 * 资金流水 Service —— 只有查询，没有写接口
 *
 * 流水只能由 VoucherService 在记账 / 冲正时写入。对外暴露 update / delete
 * 就等于给账簿开了一个「改历史」的后门，所以这里干脆不提供。
 */
public interface FinanceFlowService {

    PageResult<FinanceFlowDO> getFlowPage(FinanceFlowPageReqVO reqVO);

    FinanceFlowDO getFlow(Long id);
}
