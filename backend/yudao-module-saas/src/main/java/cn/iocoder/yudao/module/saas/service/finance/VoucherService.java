/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceReportItemRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceStatisticsRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceFlowDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.VoucherDO;

import java.time.LocalDateTime;
import java.util.List;

public interface VoucherService {

    /** 登记一张收支凭证，并立即记一笔资金流水 */
    Long createVoucher(VoucherSaveReqVO reqVO);

    /** 修改凭证：先冲正旧流水，再按新金额重新记账 */
    void updateVoucher(VoucherSaveReqVO reqVO);

    /** 删除凭证：流水不删，写反向流水冲正，凭证置为已冲正后逻辑删除 */
    void deleteVoucher(Long id);

    /** 手工冲正凭证（不删除，只把账面抵消） */
    void reverseVoucher(Long id);

    VoucherDO getVoucher(Long id);

    /**
     * 获得凭证，**包含已逻辑删除的**
     *
     * 流水页顺着 voucher_id 点回来源凭证时用：凭证被删了，但流水还在账上，
     * 得让用户看到「这张凭证已删除并已冲正」，而不是一片空白。
     */
    VoucherDO getVoucherIncludeDeleted(Long id);

    PageResult<VoucherDO> getVoucherPage(VoucherPageReqVO reqVO);

    /** 按筛选条件合计（已冲正凭证不计入） */
    FinanceStatisticsRespVO getVoucherStatistics(VoucherPageReqVO reqVO);

    /** 按月统计收支，给前端图表用 */
    List<FinanceReportItemRespVO> getMonthReport(Long deptId, LocalDateTime beginTime, LocalDateTime endTime);

    /** 按项目统计收支，给前端图表用 */
    List<FinanceReportItemRespVO> getProjectReport(Long deptId, LocalDateTime beginTime, LocalDateTime endTime);

    /** 某张凭证的全部流水（含冲正流水），用于追溯 */
    List<FinanceFlowDO> getVoucherFlowList(Long voucherId);
}
