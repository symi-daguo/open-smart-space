/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceArchiveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceArchiveRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceCheckRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceStatisticsRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceBalanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinancePeriodSummaryDTO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.VoucherDO;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.FinanceBalanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.FinanceFlowMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.VoucherMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.finance.FinanceErrorCode.*;

/**
 * 结存归档 Service
 *
 * 归档 = 把某部门某账期的收支「定格」成一条快照。
 *
 * 但「定格」不等于「焊死」：账目是会变的（补录、改错、冲正），归档如果改不了，
 * 归档页和收支登记页就会长期显示两个互相矛盾的数字，而用户没有任何按钮能让它们对上。
 * 所以这里的设计是：
 *
 *   归档   → 有则覆盖，无则新建（upsert）
 *   重新归档 → 同上，但要求已有归档行，语义对应「把这个月的账重算一遍」
 *   取消归档 → 状态改回未归档，让该账期重新可补录，补录完再重新归档
 *   对账   → 把归档值和现算值摆在一起，差异一目了然
 *
 * 同时 {@link VoucherServiceImpl} 在这条链路上加了闸：账期已归档时
 * 不允许补录/修改/删除/冲正凭证，避免快照在用户不知情的情况下过期。
 */
@Service
@Validated
@Slf4j
public class FinanceBalanceServiceImpl implements FinanceBalanceService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int BIZ_INCOME = 1;
    private static final int STATUS_RECORDED = 0;
    /** 0 未归档（含「归档后又撤销」） 1 已归档 */
    private static final int STATUS_UNARCHIVED = 0;
    private static final int STATUS_ARCHIVED = 1;
    /** 账期必须是 YYYY-MM，月份 01-12 */
    private static final Pattern PERIOD_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");

    @Resource
    private FinanceBalanceMapper financeBalanceMapper;
    @Resource
    private VoucherMapper voucherMapper;
    @Resource
    private FinanceFlowMapper financeFlowMapper;

    /**
     * 归档列表
     *
     * 「差异」是视图派生值，不是账表字段，所以在 Service 里组装成 VO 返回，
     * 不往 DO 里塞（塞了就会有人给它加 @TableField(exist = false)，越滚越乱）。
     *
     * 差异**一次算完**：先按当前页所有 (deptId, period) 求出最小/最大 pay_time，
     * 再用一条 GROUP BY 查询把这一页的现算值全取回来 —— 逐行调 summarize 会变成
     * 「翻一页 20 行打 20 次聚合、每次把一个月的凭证捞进内存」，页面数据量上来就卡死。
     */
    @Override
    public PageResult<FinanceBalanceRespVO> getBalancePage(FinanceBalancePageReqVO reqVO) {
        // 数据范围收束：结存归档是按部门+账期的快照，跨部门可见等于看别家的月结
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        PageResult<FinanceBalanceDO> pageResult = financeBalanceMapper.selectPage(reqVO);

        List<FinanceBalanceDO> rows = pageResult.getList();
        if (rows == null || rows.isEmpty()) {
            return new PageResult<>(Collections.emptyList(), pageResult.getTotal());
        }

        LocalDateTime minBegin = null;
        LocalDateTime maxEnd = null;
        for (FinanceBalanceDO row : rows) {
            YearMonth ym = YearMonth.parse(row.getPeriod());
            LocalDateTime begin = ym.atDay(1).atStartOfDay();
            LocalDateTime end = ym.plusMonths(1).atDay(1).atStartOfDay();
            if (minBegin == null || begin.isBefore(minBegin)) {
                minBegin = begin;
            }
            if (maxEnd == null || end.isAfter(maxEnd)) {
                maxEnd = end;
            }
        }
        // 一次查询拿到「这一页涉及的账期」的现算值，键 = deptId + "|" + period
        Map<String, FinancePeriodSummaryDTO> currentMap = new HashMap<>();
        for (FinancePeriodSummaryDTO summary : voucherMapper.selectPeriodSummary(minBegin, maxEnd)) {
            currentMap.put(summary.getDeptId() + "|" + summary.getPeriod(), summary);
        }

        YearMonth nowMonth = YearMonth.now();
        List<FinanceBalanceRespVO> result = new ArrayList<>(rows.size());
        for (FinanceBalanceDO row : rows) {
            FinanceBalanceRespVO vo = BeanUtils.toBean(row, FinanceBalanceRespVO.class);
            YearMonth ym = YearMonth.parse(row.getPeriod());
            vo.setPeriodEnded(ym.isBefore(nowMonth));

            FinancePeriodSummaryDTO current = currentMap.get(row.getDeptId() + "|" + row.getPeriod());
            BigDecimal curIncome = current == null ? ZERO : nullToZero(current.getIncomeTotal());
            BigDecimal curExpense = current == null ? ZERO : nullToZero(current.getExpenseTotal());
            BigDecimal curBalance = curIncome.subtract(curExpense);

            vo.setCurrentIncomeTotal(curIncome);
            vo.setCurrentExpenseTotal(curExpense);
            vo.setCurrentBalanceAmount(curBalance);
            vo.setDiffIncome(nullToZero(row.getIncomeTotal()).subtract(curIncome));
            vo.setDiffExpense(nullToZero(row.getExpenseTotal()).subtract(curExpense));
            vo.setDiffBalance(nullToZero(row.getBalanceAmount()).subtract(curBalance));
            result.add(vo);
        }
        return new PageResult<>(result, pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceBalanceArchiveRespVO archiveBalance(FinanceBalanceArchiveReqVO reqVO) {
        validatePeriod(reqVO.getPeriod());
        if (reqVO.getDeptId() == null) {
            throw exception(BALANCE_DEPT_REQUIRED);
        }
        assertBalanceDeptAllowed(reqVO.getDeptId());
        // 归档是「月结」动作：只允许归档已经结束的账期。
        // 月中归档出来的快照一定缺后面几天的凭证，而快照一落库又会冻结该账期，
        // 于是用户既改不了账、数字又是错的 —— 存量那条账期就是这么来的。
        // 校验放在这里而不是 doArchive：re-archive 修错数据时必须能对当前月重算。
        YearMonth period = YearMonth.parse(reqVO.getPeriod());
        if (!period.isBefore(YearMonth.now())) {
            throw exception(BALANCE_PERIOD_NOT_ENDED, reqVO.getPeriod());
        }
        return doArchive(reqVO.getDeptId(), reqVO.getPeriod(), false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FinanceBalanceArchiveRespVO reArchiveBalance(FinanceBalanceArchiveReqVO reqVO) {
        validatePeriod(reqVO.getPeriod());
        if (reqVO.getDeptId() == null) {
            throw exception(BALANCE_DEPT_REQUIRED);
        }
        assertBalanceDeptAllowed(reqVO.getDeptId());
        // 重新归档的前提是真的归档过；否则用户点错部门时会凭空多出一行归档
        if (financeBalanceMapper.selectByDeptIdAndPeriod(reqVO.getDeptId(), reqVO.getPeriod()) == null) {
            throw exception(BALANCE_NOT_ARCHIVED);
        }
        return doArchive(reqVO.getDeptId(), reqVO.getPeriod(), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unarchiveBalance(FinanceBalanceArchiveReqVO reqVO) {
        validatePeriod(reqVO.getPeriod());
        if (reqVO.getDeptId() == null) {
            throw exception(BALANCE_DEPT_REQUIRED);
        }
        assertBalanceDeptAllowed(reqVO.getDeptId());
        FinanceBalanceDO existing = financeBalanceMapper.selectByDeptIdAndPeriod(reqVO.getDeptId(), reqVO.getPeriod());
        if (existing == null) {
            throw exception(BALANCE_NOT_ARCHIVED);
        }
        // 不删行：归档过是事实，撤销也是事实，两者都留痕。
        // archived_time 刻意不清空 —— 撤销后它的语义从「归档时点」变成「原快照时点」，
        // 用户才知道页面上那个旧金额是哪一刻的数；前端显示成「已撤销 · 原快照 10-28 19:49」。
        FinanceBalanceDO updateObj = new FinanceBalanceDO();
        updateObj.setId(existing.getId());
        updateObj.setStatus(STATUS_UNARCHIVED);
        financeBalanceMapper.updateById(updateObj);
    }

    @Override
    public FinanceBalanceCheckRespVO checkBalance(Long deptId, String period) {
        validatePeriod(period);
        if (deptId == null) {
            throw exception(BALANCE_DEPT_REQUIRED);
        }
        assertBalanceDeptAllowed(deptId);
        FinanceStatisticsRespVO current = summarize(deptId, period);
        FinanceBalanceDO archived = financeBalanceMapper.selectByDeptIdAndPeriod(deptId, period);

        FinanceBalanceCheckRespVO resp = new FinanceBalanceCheckRespVO();
        resp.setDeptId(deptId);
        resp.setPeriod(period);
        resp.setCurrentData(current);
        if (archived == null) {
            // 没归档过就没什么可对：archived / diff / consistent 都留空，前端提示「尚未归档」
            resp.setArchived(false);
            return resp;
        }

        FinanceStatisticsRespVO archivedData = toStatistics(archived);
        resp.setArchived(true);
        resp.setArchiveStatus(archived.getStatus());
        resp.setArchivedData(archivedData);
        resp.setDiff(diffOf(archivedData, current));
        // 撤销归档的行不参与「一致」判定：它本来就不该当期末数用
        resp.setConsistent(Integer.valueOf(STATUS_ARCHIVED).equals(archived.getStatus())
                && isZero(resp.getDiff()));
        return resp;
    }

    @Override
    public FinanceStatisticsRespVO getBalanceSummary(String period, Long deptId) {
        validatePeriod(period);
        // 不传 deptId 不等于「汇总全公司」：普通用户收束到本部门，超管才允许全量
        Long requested = deptId == null || deptId == 0L ? null : deptId;
        Long scopedDeptId = DeptScopeUtils.resolveScopeDeptId(requested);
        assertBalanceDeptAllowed(scopedDeptId);
        return summarize(scopedDeptId, period);
    }

    // ==================== 私有方法 ====================

    /**
     * 真正的归档动作：按当前凭证重算，然后有则覆盖、无则新建
     *
     * 之所以 upsert 而不是直接 insert，是因为 uk_fin_balance_dept_period
     * 唯一索引只允许一行，「已归档就不能再归档」会让存量差异永远修不好。
     */
    private FinanceBalanceArchiveRespVO doArchive(Long deptId, String period, boolean mustExist) {
        // 和记账共用同一把按部门的咨询锁：并发点两次「归档」时，
        // 后到的那次一定能看到前一次写的归档行，走 update 而不是再 insert 撞唯一索引
        financeFlowMapper.lockByDeptId(deptId);

        FinanceStatisticsRespVO summary = summarize(deptId, period);
        FinanceBalanceDO existing = financeBalanceMapper.selectByDeptIdAndPeriod(deptId, period);
        if (mustExist && existing == null) {
            throw exception(BALANCE_NOT_ARCHIVED);
        }

        LocalDateTime now = LocalDateTime.now();
        FinanceBalanceDO balance = new FinanceBalanceDO();
        balance.setDeptId(deptId);
        balance.setPeriod(period);
        balance.setIncomeTotal(summary.getIncomeTotal());
        balance.setExpenseTotal(summary.getExpenseTotal());
        balance.setBalanceAmount(summary.getBalanceAmount());
        balance.setVoucherCount(summary.getVoucherCount());
        // 0 = 已撤销（只有 unarchive 会写）；本表没有草稿态，doArchive 永远直接写 1。
        // 将来若真要做「草稿 → 核对 → 定稿」，请独立引入新的状态值，
        // 不要复用 0 —— 复用会让 0 重新变成代码写不出来的死状态。
        balance.setStatus(STATUS_ARCHIVED);
        balance.setArchivedTime(now);
        if (existing == null) {
            financeBalanceMapper.insert(balance);
        } else {
            balance.setId(existing.getId());
            financeBalanceMapper.updateById(balance);
        }

        // 账期严格早于本月才算「已经结束」，当月和未来月份都会提示可能过期
        boolean periodEnded = YearMonth.parse(period).isBefore(YearMonth.now());

        FinanceBalanceArchiveRespVO resp = new FinanceBalanceArchiveRespVO();
        resp.setId(balance.getId());
        resp.setDeptId(deptId);
        resp.setPeriod(period);
        resp.setOverwritten(existing != null);
        resp.setPeriodEnded(periodEnded);
        resp.setSummary(summary);
        if (!periodEnded) {
            // 正常路径下 archiveBalance 已经硬拦了未结束账期，这里只服务 re-archive：
            // 管理员对当前月重算时必须知道「算完这个月又会锁账」。
            resp.setTip("账期 " + period + " 尚未结束。该账期为当前月，重算后本月将无法新增/修改/删除/冲正凭证"
                    + "（数字还会随新凭证变化），请在月结后再重算；如需继续记账请先「取消归档」");
        }
        return resp;
    }

    /**
     * 汇总某账期数据
     *
     * 口径说明：
     *  - 只统计 status = 0 的有效凭证。已冲正的凭证在流水上已被反向抵消，
     *    如果再计进收入/支出，金额会虚高，和 fin_flow 的余额对不上。
     *  - 结存 = 收入合计 - 支出合计，即该账期的净额；跨账期的累计余额看资金流水
     *    最后一笔的 balance_after，两个口径分别对应「月度报表」和「账户余额」。
     */
    private FinanceStatisticsRespVO summarize(Long deptId, String period) {
        YearMonth yearMonth = YearMonth.parse(period);
        LocalDateTime begin = yearMonth.atDay(1).atStartOfDay();
        LocalDateTime end = yearMonth.plusMonths(1).atDay(1).atStartOfDay();

        List<VoucherDO> vouchers = voucherMapper.selectListByPeriod(deptId, STATUS_RECORDED, begin, end);
        BigDecimal income = ZERO;
        BigDecimal expense = ZERO;
        for (VoucherDO voucher : vouchers) {
            if (voucher.getAmount() == null) {
                continue;
            }
            if (Integer.valueOf(BIZ_INCOME).equals(voucher.getBizType())) {
                income = income.add(voucher.getAmount());
            } else {
                expense = expense.add(voucher.getAmount());
            }
        }

        FinanceStatisticsRespVO resp = new FinanceStatisticsRespVO();
        resp.setIncomeTotal(income);
        resp.setExpenseTotal(expense);
        resp.setBalanceAmount(income.subtract(expense));
        resp.setVoucherCount(vouchers.size());
        return resp;
    }

    private static FinanceStatisticsRespVO toStatistics(FinanceBalanceDO balance) {
        FinanceStatisticsRespVO resp = new FinanceStatisticsRespVO();
        resp.setIncomeTotal(nullToZero(balance.getIncomeTotal()));
        resp.setExpenseTotal(nullToZero(balance.getExpenseTotal()));
        resp.setBalanceAmount(nullToZero(balance.getBalanceAmount()));
        resp.setVoucherCount(balance.getVoucherCount() == null ? 0 : balance.getVoucherCount());
        return resp;
    }

    /** diff = 归档 - 现算：正数代表归档虚高，负数代表归档偏低 */
    private static FinanceStatisticsRespVO diffOf(FinanceStatisticsRespVO archived, FinanceStatisticsRespVO current) {
        FinanceStatisticsRespVO diff = new FinanceStatisticsRespVO();
        diff.setIncomeTotal(archived.getIncomeTotal().subtract(current.getIncomeTotal()));
        diff.setExpenseTotal(archived.getExpenseTotal().subtract(current.getExpenseTotal()));
        diff.setBalanceAmount(archived.getBalanceAmount().subtract(current.getBalanceAmount()));
        diff.setVoucherCount(archived.getVoucherCount() - current.getVoucherCount());
        return diff;
    }

    private static boolean isZero(FinanceStatisticsRespVO diff) {
        return diff.getIncomeTotal().compareTo(ZERO) == 0
                && diff.getExpenseTotal().compareTo(ZERO) == 0
                && diff.getBalanceAmount().compareTo(ZERO) == 0
                && diff.getVoucherCount() == 0;
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    /**
     * 结存归档/解冻/对账/汇总的门店校验：非超管只能操作本部门（含下级）。
     * v1.1.2 收紧：历史空部门（deptId=null）不再对非超管放行，交由
     * {@link DeptScopeUtils#assertSameDept} 统一口径（ALL 放行；非 ALL 拒绝空部门）。
     */
    private void assertBalanceDeptAllowed(Long deptId) {
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            // DeptScopeUtils 抛通用参数异常，翻译成财务域错误码，前端才能给出业务提示
            throw exception(BALANCE_DEPT_NO_PERMISSION);
        }
    }

    private void validatePeriod(String period) {
        if (!StringUtils.hasText(period) || !PERIOD_PATTERN.matcher(period).matches()) {
            throw exception(BALANCE_PERIOD_INVALID);
        }
    }
}
