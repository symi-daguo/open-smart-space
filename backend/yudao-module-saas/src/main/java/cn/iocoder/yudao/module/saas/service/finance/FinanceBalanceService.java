/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceArchiveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceArchiveRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceStatisticsRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceBalanceDO;

public interface FinanceBalanceService {

    /**
     * 结存归档分页。
     *
     * 返回 VO 而不是 DO：列表要带「现算值 + 差额」四列，
     * 这些字段不落库、只由 Service 按当前凭证实时算出来，
     * 所以不能在 DO 上承载（DO 加了也查不出值）。
     */
    PageResult<FinanceBalanceRespVO> getBalancePage(FinanceBalancePageReqVO reqVO);

    /**
     * 按账期归档，返回归档记录编号
     *
     * 同一部门同一账期**已经归档过时覆盖旧快照**（而不是报错）：
     * 归档本来就该反映最新账目，锁死反而会让差异永远修不掉。
     */
    FinanceBalanceArchiveRespVO archiveBalance(FinanceBalanceArchiveReqVO reqVO);

    /**
     * 重新归档：按当前凭证重算并覆盖已有快照
     *
     * 和 {@link #archiveBalance} 的区别只有一个：这里要求归档记录已经存在，
     * 语义上对应归档页的「重新归档」按钮，不会凭空给没归档过的账期建行。
     */
    FinanceBalanceArchiveRespVO reArchiveBalance(FinanceBalanceArchiveReqVO reqVO);

    /**
     * 取消归档：把归档行状态改回「未归档/已撤销」
     *
     * 归档行不删除（保留审计痕迹），只是不再算「已归档」，
     * 于是该账期又能补录凭证了；补录完再点「重新归档」即可。
     */
    void unarchiveBalance(FinanceBalanceArchiveReqVO reqVO);

    /** 对账：返回归档值与按凭证现算值的差异 */
    FinanceBalanceCheckRespVO checkBalance(Long deptId, String period);

    /** 归档前的账期预览：该账期收入 / 支出 / 结存 / 笔数 */
    FinanceStatisticsRespVO getBalanceSummary(String period, Long deptId);
}
