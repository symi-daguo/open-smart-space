/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceReportItemRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceStatisticsRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.VoucherSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceBalanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceFlowDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.VoucherDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.FinanceBalanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.FinanceFlowMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.VoucherMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.enums.DataScopeEnum;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.finance.FinanceErrorCode.*;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;

/**
 * 收支凭证 Service
 *
 * 整个财务板块只有这一处会写 fin_flow，规则集中在这里，好审也好改：
 *
 *   新增凭证 → 记一笔流水
 *   修改凭证 → 冲正旧流水 + 记一笔新流水（两条都留在账上）
 *   删除凭证 → 冲正旧流水 + 凭证置「已冲正」+ 逻辑删除
 *   手工冲正 → 冲正旧流水 + 凭证置「已冲正」，凭证不删
 *
 * 任何时候都不 update / delete fin_flow 的历史行 —— 那是账簿，只能对冲。
 */
@Service
@Validated
@Slf4j
public class VoucherServiceImpl implements VoucherService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    /** 收支类型 */
    private static final int BIZ_INCOME = 1;
    private static final int BIZ_EXPENSE = 2;
    /** 流水方向 */
    private static final int DIRECTION_IN = 1;
    private static final int DIRECTION_OUT = 2;
    /** 凭证状态 */
    private static final int STATUS_RECORDED = 0;
    private static final int STATUS_REVERSED = 1;
    /** 结存归档状态：1 已归档 */
    private static final int BALANCE_ARCHIVED = 1;
    /** 跨模块（项目）批量取名用：IN 查询一次不超过这个数量 */
    private static final int PROJECT_BATCH_SIZE = 500;
    /** 单号每日序号上限：4 位序号最多到 9999，再多就该走别的方案而不是静默溢出 */
    private static final long MAX_VOUCHER_SEQ = 9999L;

    private static final DateTimeFormatter NO_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter PERIOD_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    @Resource
    private VoucherMapper voucherMapper;
    @Resource
    private FinanceFlowMapper financeFlowMapper;
    @Resource
    private FinanceBalanceMapper financeBalanceMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private EleContractMapper contractMapper;

    // ==================== 写 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createVoucher(VoucherSaveReqVO reqVO) {
        // 只传了项目没传合同时，按项目反查合同回填 contract_id。
        // 售后/Agent 建凭证都只带 projectId，不回填的话合同「已收」永远是 0。
        // 必须在 validate 之前回填，让回填出来的合同也走一遍存在性/部门校验。
        fillContractIdIfAbsent(reqVO);
        validateVoucherForSave(reqVO);
        // 账期已归档则不允许再往这个月补录：归档行是快照，补录会让它和账目对不上
        assertPeriodNotArchived(reqVO.getDeptId(), reqVO.getPayTime());

        VoucherDO voucher = BeanUtils.toBean(reqVO, VoucherDO.class);
        voucher.setId(null);
        voucher.setVoucherNo(generateVoucherNo(voucher.getBizType()));
        voucher.setStatus(STATUS_RECORDED);
        normalizeTypes(voucher);
        voucherMapper.insert(voucher);

        // 登记即记账：凭证是「业务单据」，流水是「钱的动向」，两者一一对应
        recordFlow(voucher, false, "收支登记：" + voucher.getVoucherNo());
        return voucher.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVoucher(VoucherSaveReqVO reqVO) {
        VoucherDO old = validateVoucherExists(reqVO.getId());
        if (isReversed(old)) {
            throw exception(VOUCHER_REVERSED_CANNOT_UPDATE);
        }
        validateVoucherForSave(reqVO);
        // 改单时「原门店」也要校验：只校验新 deptId 的话，知道 id 就能把别人的凭证
        // 改挂到自己门店（同时把原门店的账面冲平）
        assertVoucherDeptAllowed(old.getDeptId());
        // 原账期和新账期都要校验：改月份等于同时动两个月的账
        assertPeriodNotArchived(old.getDeptId(), old.getPayTime());
        assertPeriodNotArchived(reqVO.getDeptId(), reqVO.getPayTime());

        // 改归属部门时本事务要先后锁两个部门。若两个用户同时对调（A→B、B→A），
        // 就会 A 持 101 等 102、B 持 102 等 101 —— PG 判定死锁并 abort 一个，
        // 用户看到与业务无关的 500。这里按 deptId 升序先把两把锁一次拿全。
        lockDeptsInOrder(old.getDeptId(), reqVO.getDeptId());

        // 1. 先把旧金额从账面上抵消掉（不删旧流水）
        recordFlow(old, true, "凭证修改冲正：" + old.getVoucherNo());

        // 2. 更新凭证本体。单号与状态不让前端改：单号是追溯锚点，状态由冲正流程管理
        VoucherDO updateObj = BeanUtils.toBean(reqVO, VoucherDO.class);
        updateObj.setVoucherNo(null);
        updateObj.setStatus(null);
        normalizeTypes(updateObj);
        // 这两个字段交给 updateNullableAssociations 显式写（要支持写 null），
        // 这里必须置空，否则同一条 SQL 里会出现两次 project_id = ? ，PG 直接报
        // "multiple assignments to same column"。
        updateObj.setProjectId(null);
        updateObj.setContractId(null);
        updateObj.setCustomerId(null);
        voucherMapper.updateById(updateObj);
        // updateById 会跳过 null 字段：用户把「关联项目/合同/客户」清空后，旧值会留在库里，
        // 报表继续按旧项目归集且毫无提示。这三个字段必须走 wrapper 显式 set。
        voucherMapper.updateNullableAssociations(
                reqVO.getId(), reqVO.getProjectId(), reqVO.getContractId(), reqVO.getCustomerId());

        // 3. 按修改后的金额重新记账。重新查一次，避免用前端传的残缺对象算余额
        VoucherDO latest = voucherMapper.selectById(reqVO.getId());
        recordFlow(latest, false, "凭证修改后重新记账：" + latest.getVoucherNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteVoucher(Long id) {
        VoucherDO voucher = validateVoucherExists(id);
        // 删除会冲正这笔钱：跨门店删别人的凭证等于替别人抹账，必须拦
        assertVoucherDeptAllowed(voucher.getDeptId());
        assertPeriodNotArchived(voucher.getDeptId(), voucher.getPayTime());
        if (!isReversed(voucher)) {
            recordFlow(voucher, true, "凭证删除冲正：" + voucher.getVoucherNo());
            // 打上已冲正标记：即便凭证进了回收站，也能看出这笔账已经被反向抵消过
            VoucherDO updateObj = new VoucherDO();
            updateObj.setId(id);
            updateObj.setStatus(STATUS_REVERSED);
            voucherMapper.updateById(updateObj);
        }
        voucherMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseVoucher(Long id) {
        VoucherDO voucher = validateVoucherExists(id);
        // 冲正同样是把钱从别的门店账面上抹掉，理由同删除
        assertVoucherDeptAllowed(voucher.getDeptId());
        if (isReversed(voucher)) {
            throw exception(VOUCHER_ALREADY_REVERSED);
        }
        // 冲正会把该笔金额从账面抹掉，同样会让已归档快照失衡
        assertPeriodNotArchived(voucher.getDeptId(), voucher.getPayTime());
        recordFlow(voucher, true, "凭证冲正：" + voucher.getVoucherNo());

        VoucherDO updateObj = new VoucherDO();
        updateObj.setId(id);
        updateObj.setStatus(STATUS_REVERSED);
        voucherMapper.updateById(updateObj);
    }

    // ==================== 读 ====================

    @Override
    public VoucherDO getVoucher(Long id) {
        VoucherDO voucher = voucherMapper.selectById(id);
        // 详情与列表同口径：按 id 直查原先能绕过部门收束，改一个 id 就能读别家凭证
        if (voucher != null) {
            assertVoucherDeptAllowed(voucher.getDeptId());
        }
        return voucher;
    }

    @Override
    public VoucherDO getVoucherIncludeDeleted(Long id) {
        VoucherDO voucher = voucherMapper.selectByIdIncludeDeleted(id);
        if (voucher != null) {
            assertVoucherDeptAllowed(voucher.getDeptId());
        }
        return voucher;
    }

    /** 项目 → 合同：同一项目可能有多份，取最新一份未作废的 */
    private void fillContractIdIfAbsent(VoucherSaveReqVO reqVO) {
        if (reqVO.getContractId() != null || reqVO.getProjectId() == null) {
            return;
        }
        EleContractDO contract = contractMapper.selectLatestByProjectId(reqVO.getProjectId());
        if (contract != null) {
            reqVO.setContractId(contract.getId());
        }
    }

    @Override
    public PageResult<VoucherDO> getVoucherPage(VoucherPageReqVO reqVO) {
        // 数据范围收束：不传 deptId 时限定到本部门。
        // 财务是最敏感的一处 —— 原来把 deptId=101 改成 102 就能读别家全部凭证与金额。
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return voucherMapper.selectPage(reqVO);
    }

    @Override
    public FinanceStatisticsRespVO getVoucherStatistics(VoucherPageReqVO reqVO) {
        // 已冲正的凭证在账面上已被反向抵消，不能重复计入合计，否则收支会虚高
        VoucherPageReqVO query = BeanUtils.toBean(reqVO, VoucherPageReqVO.class);
        if (query.getStatus() == null) {
            query.setStatus(STATUS_RECORDED);
        }
        List<VoucherDO> list = voucherMapper.selectListForStatistics(query);

        FinanceStatisticsRespVO resp = new FinanceStatisticsRespVO();
        BigDecimal income = ZERO;
        BigDecimal expense = ZERO;
        for (VoucherDO voucher : list) {
            if (voucher.getAmount() == null) {
                continue;
            }
            if (Integer.valueOf(BIZ_INCOME).equals(voucher.getBizType())) {
                income = income.add(voucher.getAmount());
            } else {
                expense = expense.add(voucher.getAmount());
            }
        }
        resp.setIncomeTotal(income);
        resp.setExpenseTotal(expense);
        resp.setBalanceAmount(income.subtract(expense));
        resp.setVoucherCount(list.size());
        return resp;
    }

    @Override
    public List<FinanceReportItemRespVO> getMonthReport(Long deptId, LocalDateTime beginTime, LocalDateTime endTime) {
        List<VoucherDO> list = voucherMapper.selectListForReport(buildReportQuery(deptId, beginTime, endTime));

        // TreeMap：账期天然有序，前端图表不用再排一次
        Map<String, FinanceReportItemRespVO> buckets = new TreeMap<>();
        for (VoucherDO voucher : list) {
            if (voucher.getPayTime() == null) {
                continue;
            }
            String period = voucher.getPayTime().format(PERIOD_FMT);
            FinanceReportItemRespVO item = buckets.computeIfAbsent(period, key -> {
                FinanceReportItemRespVO created = new FinanceReportItemRespVO();
                created.setLabel(key);
                return created;
            });
            accumulate(item, voucher);
        }
        return new ArrayList<>(buckets.values());
    }

    @Override
    public List<FinanceReportItemRespVO> getProjectReport(Long deptId, LocalDateTime beginTime, LocalDateTime endTime) {
        List<VoucherDO> list = voucherMapper.selectListForReport(buildReportQuery(deptId, beginTime, endTime));

        Map<Long, FinanceReportItemRespVO> buckets = new HashMap<>();
        for (VoucherDO voucher : list) {
            Long projectId = voucher.getProjectId();
            FinanceReportItemRespVO item = buckets.computeIfAbsent(projectId, key -> {
                FinanceReportItemRespVO created = new FinanceReportItemRespVO();
                created.setProjectId(key);
                created.setLabel(key == null ? "未关联项目" : "项目 " + key);
                return created;
            });
            accumulate(item, voucher);
        }

        // 一次性把项目名补齐（IN 查询，不循环单查）；查不到的保留「项目 {id}」兜底
        fillProjectNames(buckets.values());

        List<FinanceReportItemRespVO> result = new ArrayList<>(buckets.values());
        // 显式写泛型参数，避免链式 reversed() 时类型推断失败
        result.sort(Comparator.<FinanceReportItemRespVO, BigDecimal>comparing(
                FinanceReportItemRespVO::getIncomeTotal).reversed());
        return result;
    }

    /** 报表横轴不能是一串雪花 ID：批量取项目名，取不到就退回编号 */
    private void fillProjectNames(Collection<FinanceReportItemRespVO> items) {
        Set<Long> projectIds = items.stream()
                .map(FinanceReportItemRespVO::getProjectId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (projectIds.isEmpty()) {
            return;
        }
        Map<Long, String> nameMap = new HashMap<>();
        List<Long> idList = new ArrayList<>(projectIds);
        for (int from = 0; from < idList.size(); from += PROJECT_BATCH_SIZE) {
            List<Long> batch = idList.subList(from, Math.min(from + PROJECT_BATCH_SIZE, idList.size()));
            for (ProjectDO project : projectMapper.selectByIds(batch)) {
                if (StringUtils.hasText(project.getName())) {
                    nameMap.put(project.getId(), project.getName());
                }
            }
        }
        for (FinanceReportItemRespVO item : items) {
            String name = item.getProjectId() == null ? null : nameMap.get(item.getProjectId());
            if (name != null) {
                item.setProjectName(name);
                item.setLabel(name);
            }
        }
    }

    @Override
    public List<FinanceFlowDO> getVoucherFlowList(Long voucherId) {
        return financeFlowMapper.selectListByVoucherId(voucherId);
    }

    // ==================== 记账核心 ====================

    /**
     * 记一笔流水（reverse = true 时为冲正）
     *
     * 余额连续性的算法：
     *   新余额 = 该部门最后一条流水的 balance_after ± 本笔金额
     *
     * 「读上一条 → 算本笔 → 插入」这三步必须对同一部门串行，否则两个出纳同时录账
     * 会读到同一个 balance_after，写出两条互相矛盾的余额。串行化用
     * pg_advisory_xact_lock(部门编号) 实现：锁跟着事务走，commit 时自动释放，
     * 不同部门之间互不阻塞。详见 FinanceFlowMapper#lockByDeptId。
     *
     * 注意 amount 永远存正数，方向由 direction 表达。冲正不是「负数金额」，
     * 而是「方向相反、金额相同」的另一笔，这样流水表里每行都能独立读懂。
     */
    private void recordFlow(VoucherDO voucher, boolean reverse, String remark) {
        // 必须在同一事务里加锁：事务外的锁会在语句结束时立刻释放，等于没锁。
        // 顺序也不能反 —— 先拿锁再读基数，反了就白锁（单线程测不出来）。
        financeFlowMapper.lockByDeptId(lockKeyOfDept(voucher.getDeptId()));

        // 拿到锁之后再查一次归档状态。调用入口那次 check 在锁外，
        // 月结正好在「它查完」和「月结归档提交」之间时，这笔账会记进已归档的月份，
        // 归档快照与账目从此差一笔，而且没有任何提示。
        // 月结侧是「先 lockByDeptId 再 summarize」，两边抢的是同一把锁，
        // 这里重查就一定能看到对方已提交的归档行。早失败的那次 assertion 保留（省掉无谓的锁等待）。
        assertPeriodNotArchived(voucher.getDeptId(), voucher.getPayTime());

        int direction = FinanceBalanceCalc.resolveDirection(voucher.getBizType(), reverse);
        BigDecimal amount = voucher.getAmount() == null ? ZERO : voucher.getAmount();
        BigDecimal lastBalance = currentBalance(voucher.getDeptId());
        BigDecimal balanceAfter = FinanceBalanceCalc.calcBalanceAfter(lastBalance, amount, direction);

        FinanceFlowDO flow = new FinanceFlowDO();
        flow.setVoucherId(voucher.getId());
        flow.setDeptId(voucher.getDeptId());
        flow.setDirection(direction);
        flow.setAmount(amount);
        flow.setBalanceAfter(balanceAfter);
        flow.setBizNo(voucher.getVoucherNo());
        flow.setRemark(remark);
        // 流水不继承 BaseDO，字段填充器不会生效，记账人和记账时间只能手写
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        flow.setCreator(userId == null ? null : userId.toString());
        flow.setCreateTime(LocalDateTime.now());
        financeFlowMapper.insert(flow);
    }

    /**
     * 咨询锁的 key：部门编号
     *
     * 历史数据里 dept_id 理论上是 NOT NULL，但真出现空值时不能抛异常 ——
     * 用 0 兜底，让这类脏数据也走同一条串行路径（全部门共用一把锁，慢但正确）。
     */
    private static Long lockKeyOfDept(Long deptId) {
        return deptId == null ? 0L : deptId;
    }

    /**
     * 一次事务里要锁多个部门时，**必须按 deptId 升序取锁**
     *
     * 两个用户同时对调凭证归属（A→B 与 B→A）时，若各自按「旧部门 → 新部门」的顺序拿锁，
     * 就是交叉等待；统一升序后，第二个事务只会等第一个，不会成环。
     */
    private void lockDeptsInOrder(Long fromDeptId, Long toDeptId) {
        Long low = lockKeyOfDept(fromDeptId);
        Long high = lockKeyOfDept(toDeptId);
        if (low.equals(high)) {
            financeFlowMapper.lockByDeptId(low);
            return;
        }
        long first = Math.min(low, high);
        long second = Math.max(low, high);
        financeFlowMapper.lockByDeptId(first);
        financeFlowMapper.lockByDeptId(second);
    }

    /** 部门当前余额 = 最后一条流水的 balance_after；没有流水则为 0 */
    private BigDecimal currentBalance(Long deptId) {
        FinanceFlowDO last = financeFlowMapper.selectLastByDeptId(deptId);
        if (last == null || last.getBalanceAfter() == null) {
            return ZERO;
        }
        return last.getBalanceAfter();
    }

    // ==================== 校验与工具 ====================

    private VoucherDO validateVoucherExists(Long id) {
        if (id == null) {
            throw exception(VOUCHER_NOT_EXISTS);
        }
        VoucherDO voucher = voucherMapper.selectById(id);
        if (voucher == null) {
            throw exception(VOUCHER_NOT_EXISTS);
        }
        return voucher;
    }

    private boolean isReversed(VoucherDO voucher) {
        return Integer.valueOf(STATUS_REVERSED).equals(voucher.getStatus());
    }

    /**
     * 账期已归档就不许再动这个月的账
     *
     * 归档行是「定格」的快照，如果还能往里补录/改/删/冲正，快照马上和账目对不上，
     * 而用户会同时看到「结存归档」页和「收支登记」页两个互相矛盾的数字。
     *
     * 用户要补录的路径是：结存归档页点「取消归档」→ 补录 → 点「重新归档」。
     * 报错文案把这条路直接写出来，避免用户卡在这里不知道该干什么。
     */
    private void assertPeriodNotArchived(Long deptId, LocalDateTime payTime) {
        if (deptId == null || payTime == null) {
            return;
        }
        String period = payTime.format(PERIOD_FMT);
        FinanceBalanceDO archived = financeBalanceMapper.selectByDeptIdAndPeriod(deptId, period);
        if (archived != null && Integer.valueOf(BALANCE_ARCHIVED).equals(archived.getStatus())) {
            throw exception(VOUCHER_PERIOD_ARCHIVED, period);
        }
    }

    private void validateVoucherForSave(VoucherSaveReqVO reqVO) {
        if (reqVO.getDeptId() == null) {
            throw exception(VOUCHER_DEPT_REQUIRED);
        }
        Integer bizType = reqVO.getBizType();
        if (bizType == null || (bizType != BIZ_INCOME && bizType != BIZ_EXPENSE)) {
            throw exception(VOUCHER_BIZ_TYPE_INVALID);
        }
        BigDecimal amount = reqVO.getAmount();
        if (amount == null || amount.compareTo(ZERO) <= 0) {
            throw exception(VOUCHER_AMOUNT_INVALID);
        }
        // stripTrailingZeros：12800.500 其实只有两位有效小数，不该被拦
        if (amount.stripTrailingZeros().scale() > 2) {
            throw exception(VOUCHER_AMOUNT_SCALE_INVALID);
        }
        if (bizType == BIZ_INCOME && !StringUtils.hasText(reqVO.getIncomeType())) {
            throw exception(VOUCHER_INCOME_TYPE_REQUIRED);
        }
        if (bizType == BIZ_EXPENSE && !StringUtils.hasText(reqVO.getExpenseType())) {
            throw exception(VOUCHER_EXPENSE_TYPE_REQUIRED);
        }
        if (reqVO.getPayTime() == null) {
            throw exception(VOUCHER_PAY_TIME_REQUIRED);
        }
        assertVoucherDeptAllowed(reqVO.getDeptId());
    }

    /**
     * 写凭证时的门店归属校验
     *
     * <p>原来只校验「deptId 非空」，等于任何一把带 finance.voucher 授权的 key
     * 都能往 101/102/… 任意门店记账，而记账是只增不改的会计记录，错了要走反向凭证。
     *
     * <p>超管例外：财务集中管理是真实场景（总部一个人管所有门店的账），
     * 所以 {@code ALL} 范围直接放行；非超管只能写「本部门 + 下级」。
     * DeptScopeUtils 抛的是通用 IllegalArgumentException，这里翻译成财务域错误码，
     * 前端才能看到「无权往该门店记账」而不是一句泛化参数错误。
     */
    private void assertVoucherDeptAllowed(Long deptId) {
        if (DeptScopeUtils.getCurrentScope() == DataScopeEnum.ALL) {
            return;
        }
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(VOUCHER_DEPT_NO_PERMISSION);
        }
    }

    /**
     * 收支类别互斥：收入凭证不保留支出类别，反之亦然
     *
     * 用空串而不是 null，是因为 updateById 默认忽略 null 字段 —— 从「支出」
     * 改成「收入」时如果置 null，旧的 expense_type 会残留在库里。
     */
    private void normalizeTypes(VoucherDO voucher) {
        if (Integer.valueOf(BIZ_INCOME).equals(voucher.getBizType())) {
            voucher.setExpenseType("");
        } else {
            voucher.setIncomeType("");
        }
    }

    /**
     * 生成凭证单号：收入 SZ / 支出 ZZ + yyyyMMdd + 4 位当日序号
     *
     * 序号取**当日同前缀的最大单号 + 1**，不是 count：
     * 删掉一张凭证后 count 会变小，再取号就会生成一张「号已经被用过」的凭证，
     * 而流水表的 biz_no 冗余了凭证号，重号会让两笔钱在流水页上看起来是同一笔。
     *
     * 「读 MAX → 加 1 → 插入」是读改写，必须串行：这里先取一把按前缀的事务级咨询锁
     * （见 VoucherMapper#lockVoucherNoPrefix），否则两个人同一秒录入会拿到同一个号，
     * 撞上 uk_fin_voucher_no 变成一个 500。
     *
     * 序号上限 9999：`%04d` 到 10000 会变成 5 位，而字符串 MAX 永远还返回 9999，
     * 于是当天剩下的录入全部撞唯一索引。宁可明确报错，也不要变成一个无解的 500。
     */
    private String generateVoucherNo(Integer bizType) {
        String prefix = (Integer.valueOf(BIZ_INCOME).equals(bizType) ? "SZ" : "ZZ")
                + LocalDate.now().format(NO_DATE_FMT);
        voucherMapper.lockVoucherNoPrefix(prefix.hashCode());

        String maxNo = voucherMapper.selectMaxVoucherNoByPrefix(prefix);
        long seq = 1L;
        if (StringUtils.hasText(maxNo) && maxNo.length() > prefix.length()) {
            try {
                seq = Long.parseLong(maxNo.substring(prefix.length())) + 1L;
            } catch (NumberFormatException ex) {
                // 存量脏号（如 SZ20261029ABC）不该让整笔业务失败，退回从 0001 起
                log.warn("[generateVoucherNo][前缀({}) 下最大单号({}) 不是「前缀+序号」格式，退回从 0001 起]", prefix, maxNo);
            }
        }
        if (seq > MAX_VOUCHER_SEQ) {
            throw exception(VOUCHER_NO_EXHAUSTED);
        }
        return prefix + String.format("%04d", seq);
    }

    /** 报表查询条件：默认只看有效凭证，时间窗缺省为最近 12 个月 */
    private VoucherPageReqVO buildReportQuery(Long deptId, LocalDateTime beginTime, LocalDateTime endTime) {
        LocalDateTime end = endTime == null ? LocalDateTime.now() : endTime;
        LocalDateTime begin = beginTime == null ? end.minusMonths(11).withDayOfMonth(1).toLocalDate().atStartOfDay() : beginTime;

        VoucherPageReqVO query = new VoucherPageReqVO();
        query.setDeptId(deptId);
        query.setStatus(STATUS_RECORDED);
        query.setPayTimeBegin(begin);
        query.setPayTimeEnd(end);
        return query;
    }

    private static void accumulate(FinanceReportItemRespVO item, VoucherDO voucher) {
        if (voucher.getAmount() == null) {
            return;
        }
        if (Integer.valueOf(BIZ_INCOME).equals(voucher.getBizType())) {
            item.setIncomeTotal(item.getIncomeTotal().add(voucher.getAmount()));
        } else {
            item.setExpenseTotal(item.getExpenseTotal().add(voucher.getAmount()));
        }
    }
}
