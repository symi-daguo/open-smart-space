/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeDetailRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeFlowRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIePageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ProjectIeSummaryRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.ProjectIeAggDTO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.ProjectReceivedDTO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.ProjectIeMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.finance.FinanceErrorCode.PROJECT_IE_EXPORT_TOO_MANY_ROWS;
import static cn.iocoder.yudao.module.saas.finance.FinanceErrorCode.PROJECT_IE_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.finance.FinanceErrorCode.PROJECT_IE_PROJECT_NOT_EXISTS;

/**
 * 项目收支（项目维度）Service 实现
 *
 * <h3>这一页回答什么</h3>
 * 「这个项目合同多少钱、已经收回来多少、还差多少」。
 * 不是收支登记（一笔一笔的钱），也不是资金流水（余额怎么变的）。
 *
 * <h3>两个口径说明（都写在页面底部，用户能自己核对）</h3>
 * <ol>
 *   <li><b>合同额</b>取项目关联方案的折后总额（plan_main.final_amount），
 *       只算状态 >= 3（已签约 / 施工中 / 已完工）。prj_project 表本身不存金额，
 *       冗余一份会在方案改价后立刻对不上。这与「项目统计」页的签约金额同口径。</li>
 *   <li><b>签约时间</b>取 prj_project.sign_time（签约链路在合同签署完成时写入的真实时间）。
 *       以前用 create_time 冒充，会把未签约项目算进签约窗口；现已改回真实列。</li>
 * </ol>
 *
 * <h3>钱怎么归到项目上</h3>
 * fin_voucher 早就有 project_id（收支登记表单里就有「关联项目」下拉），
 * 所以不需要新增列、不需要改表单，直接 LEFT JOIN 语义按 project_id 归集。
 * project_id 为 NULL 的凭证归不到任何项目，这部分**不计入**回款，
 * 但会在汇总条里明确说「另有 N 笔未关联项目，未计入」。
 */
@Service
@Validated
@Slf4j
public class ProjectIeServiceImpl implements ProjectIeService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /** 回款率保留一位小数：50.0% 比 50.0374% 更好读，也比 50% 更能区分 50.4% */
    private static final int RATE_SCALE = 1;
    /** 单页上限，与 PageParam 的 @Max(200) 对齐（导出走内部循环，不受此限） */
    private static final int MAX_PAGE_SIZE = 200;
    /** 导出内部每批取的条数 */
    private static final int EXPORT_BATCH_SIZE = 500;

    @Resource
    private ProjectIeMapper projectIeMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private AdminUserApi adminUserApi;

    // ==================== 分页 ====================

    @Override
    public ProjectIePageRespVO getProjectIePage(ProjectIePageReqVO reqVO) {
        Long tenantId = TenantContextHolder.getTenantId();
        List<Long> deptIds = resolveDeptIds(reqVO.getDeptId());
        String keyword = trimToNull(reqVO.getKeyword());
        LocalDateTime signStart = reqVO.getSignDateStart() == null
                ? null : reqVO.getSignDateStart().atStartOfDay();
        // 止日期当天要算进来：传 23:59:59 会漏掉 23:59:59.5 那一笔，所以取次日零点做开区间
        LocalDateTime signEnd = reqVO.getSignDateEnd() == null
                ? null : reqVO.getSignDateEnd().plusDays(1).atStartOfDay();

        Long total = TenantUtils.executeIgnore(() -> projectIeMapper.selectPageCount(
                tenantId, deptIds, keyword, reqVO.getOwnerUserId(), signStart, signEnd));
        long totalCount = total == null ? 0 : total;

        ProjectIePageRespVO resp = new ProjectIePageRespVO();
        resp.setTotal(totalCount);
        resp.setSummary(buildSummary(tenantId, deptIds, keyword, reqVO.getOwnerUserId(),
                signStart, signEnd, totalCount));

        if (totalCount == 0) {
            // 空结果也要返回 summary（全 0 + 未关联提示），前端汇总条才不会显示成空白
            resp.setList(List.of());
            return resp;
        }

        int pageNo = reqVO.getPageNo() == null || reqVO.getPageNo() < 1 ? 1 : reqVO.getPageNo();
        int pageSize = reqVO.getPageSize() == null || reqVO.getPageSize() < 1
                ? 10 : Math.min(reqVO.getPageSize(), MAX_PAGE_SIZE);
        int offset = (pageNo - 1) * pageSize;

        List<ProjectIeRespVO> rows = TenantUtils.executeIgnore(() -> projectIeMapper.selectPageRows(
                tenantId, deptIds, keyword, reqVO.getOwnerUserId(), signStart, signEnd,
                pageSize, offset));
        fillReceived(tenantId, rows);
        resp.setList(rows);
        return resp;
    }

    // ==================== 明细 ====================

    @Override
    public ProjectIeDetailRespVO getProjectIeDetail(Long projectId) {
        if (projectId == null) {
            throw exception(PROJECT_IE_PROJECT_NOT_EXISTS);
        }
        ProjectDO project = projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_IE_PROJECT_NOT_EXISTS);
        }
        // 明细是「按 id 直接取一条」，绕过了分页里的部门过滤，
        // 不显式校验就能改一下 URL 里的 projectId 读到别家门店的合同额和回款
        assertProjectDept(project.getDeptId());

        Long tenantId = TenantContextHolder.getTenantId();
        // 明细不套用列表的筛选条件（keyword / 日期 / 业务员）：用户点的是这一行，
        // 就该看到这个项目的完整情况，而不是「符合我当前筛选的那部分」
        ProjectIeRespVO header = TenantUtils.executeIgnore(() -> projectIeMapper.selectRowByProjectId(
                tenantId, projectId, null, null, null, null, null));
        if (header == null) {
            // 项目存在但主查询查不到：只可能是并发删除，按不存在处理比返回半个对象好
            throw exception(PROJECT_IE_PROJECT_NOT_EXISTS);
        }
        List<ProjectIeRespVO> single = new ArrayList<>(1);
        single.add(header);
        fillReceived(tenantId, single);

        List<ProjectIeFlowRespVO> flows = TenantUtils.executeIgnore(
                () -> projectIeMapper.selectFlowsByProject(tenantId, projectId));
        fillOperatorNames(flows);
        Long flowCount = TenantUtils.executeIgnore(
                () -> projectIeMapper.selectFlowCountByProject(tenantId, projectId));

        ProjectIeDetailRespVO detail = new ProjectIeDetailRespVO();
        detail.setHeader(header);
        detail.setFlows(flows == null ? List.of() : flows);
        detail.setFlowCount(flowCount == null ? 0L : flowCount);
        return detail;
    }

    // ==================== 导出 ====================

    @Override
    public List<ProjectIeRespVO> getProjectIeRowsForExport(ProjectIePageReqVO reqVO, int maxRows) {
        Long tenantId = TenantContextHolder.getTenantId();
        List<Long> deptIds = resolveDeptIds(reqVO.getDeptId());
        String keyword = trimToNull(reqVO.getKeyword());
        LocalDateTime signStart = reqVO.getSignDateStart() == null
                ? null : reqVO.getSignDateStart().atStartOfDay();
        LocalDateTime signEnd = reqVO.getSignDateEnd() == null
                ? null : reqVO.getSignDateEnd().plusDays(1).atStartOfDay();

        Long total = TenantUtils.executeIgnore(() -> projectIeMapper.selectPageCount(
                tenantId, deptIds, keyword, reqVO.getOwnerUserId(), signStart, signEnd));
        long totalCount = total == null ? 0 : total;
        if (totalCount > maxRows) {
            // 先数再导：查出来再判断意味着这几万行已经进内存了，正是要避免的事
            throw exception(PROJECT_IE_EXPORT_TOO_MANY_ROWS, totalCount, maxRows);
        }
        if (totalCount == 0) {
            return List.of();
        }

        // 分批翻页：一次 LIMIT 5万 会把整批行留在 PG 的服务端游标里，
        // 中途用户取消下载就一直占着连接；500 一批，内存和连接都可控
        List<ProjectIeRespVO> all = new ArrayList<>((int) Math.min(totalCount, maxRows));
        int pageNo = 1;
        while (all.size() < totalCount) {
            int offset = (pageNo - 1) * EXPORT_BATCH_SIZE;
            int size = (int) Math.min(EXPORT_BATCH_SIZE, totalCount - all.size());
            List<ProjectIeRespVO> batch = TenantUtils.executeIgnore(
                    () -> projectIeMapper.selectPageRows(tenantId, deptIds, keyword,
                            reqVO.getOwnerUserId(), signStart, signEnd, size, offset));
            if (batch == null || batch.isEmpty()) {
                break;
            }
            all.addAll(batch);
            if (batch.size() < size) {
                break;
            }
            pageNo++;
        }
        fillReceived(tenantId, all);
        return all;
    }

    // ==================== 汇总与填充 ====================

    /**
     * 汇总条：与列表同口径
     *
     * 三个查询各自独立，不能从当前页累加：
     *   - 项目数 / 合同总额 → 一条聚合
     *   - 已回款 → 整个筛选集的回款（不是当前页）
     *   - 未关联项目的收入 → 只按部门收束（这类凭证根本没有项目）
     */
    private ProjectIeSummaryRespVO buildSummary(Long tenantId, List<Long> deptIds, String keyword,
                                                Long ownerUserId, LocalDateTime signStart,
                                                LocalDateTime signEnd, long totalCount) {
        ProjectIeSummaryRespVO summary = new ProjectIeSummaryRespVO();
        long projectCount = totalCount;

        ProjectIeAggDTO projectAgg = TenantUtils.executeIgnore(
                () -> projectIeMapper.selectSummaryProject(tenantId, deptIds, keyword,
                        ownerUserId, signStart, signEnd));
        BigDecimal contractAmount = scale2(projectAgg == null ? null : projectAgg.getContractAmount());
        if (projectAgg != null && projectAgg.getProjectCount() != null) {
            // 用聚合查询的项目数覆盖 count(*)：两者同源，理论上相等，
            // 但以真正参与金额合计的那次查询为准，避免「128 个项目、127 个的金额」
            projectCount = projectAgg.getProjectCount();
        }

        ProjectIeAggDTO receivedAgg = TenantUtils.executeIgnore(
                () -> projectIeMapper.selectSummaryReceived(tenantId, deptIds, keyword,
                        ownerUserId, signStart, signEnd));
        BigDecimal receivedAmount = scale2(receivedAgg == null ? null : receivedAgg.getReceivedAmount());

        ProjectIeAggDTO unlinkedAgg = TenantUtils.executeIgnore(
                () -> projectIeMapper.selectUnlinkedIncome(tenantId, deptIds));

        summary.setProjectCount(projectCount);
        summary.setContractAmount(contractAmount);
        summary.setReceivedAmount(receivedAmount);
        summary.setUnreceivedAmount(unreceived(contractAmount, receivedAmount));
        summary.setReceiveRate(rate(receivedAmount, contractAmount));
        summary.setUnlinkedCount(unlinkedAgg == null || unlinkedAgg.getUnlinkedCount() == null
                ? 0L : unlinkedAgg.getUnlinkedCount());
        summary.setUnlinkedAmount(scale2(unlinkedAgg == null ? null : unlinkedAgg.getUnlinkedAmount()));
        return summary;
    }

    /**
     * 批量补当前页的回款，并算未回款与回款率
     *
     * 一条 IN 查询覆盖整页，不做逐行查询（N+1）。项目 id 为空列表时直接跳过 ——
     * 拼出 `IN ()` 是语法错误，不是「查不到」。
     */
    private void fillReceived(Long tenantId, List<ProjectIeRespVO> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> projectIds = new LinkedHashSet<>();
        for (ProjectIeRespVO row : rows) {
            if (row.getProjectId() != null) {
                projectIds.add(row.getProjectId());
            }
        }
        Map<Long, BigDecimal> receivedMap = new HashMap<>();
        if (!projectIds.isEmpty()) {
            List<Long> idList = new ArrayList<>(projectIds);
            List<ProjectReceivedDTO> received = TenantUtils.executeIgnore(
                    () -> projectIeMapper.selectReceivedByProjectIds(tenantId, idList));
            if (received != null) {
                for (ProjectReceivedDTO dto : received) {
                    if (dto != null && dto.getProjectId() != null) {
                        receivedMap.put(dto.getProjectId(), scale2(dto.getReceivedAmount()));
                    }
                }
            }
        }

        for (ProjectIeRespVO row : rows) {
            BigDecimal contractAmount = scale2(row.getContractAmount());
            BigDecimal receivedAmount = row.getProjectId() == null
                    ? ZERO : receivedMap.getOrDefault(row.getProjectId(), ZERO);
            row.setContractAmount(contractAmount);
            row.setReceivedAmount(receivedAmount);
            row.setUnreceivedAmount(unreceived(contractAmount, receivedAmount));
            row.setReceiveRate(rate(receivedAmount, contractAmount));
        }
    }

    /**
     * 经办人姓名
     *
     * fin_voucher.creator 存的是用户 id 的字符串（框架的字段填充器写进去的），
     * 直接展示是一串雪花号。这里批量翻成昵称，翻不到就留空（前端显示「—」），
     * 不退回 id —— 一串数字对用户没有任何意义。
     */
    private void fillOperatorNames(List<ProjectIeFlowRespVO> flows) {
        if (flows == null || flows.isEmpty()) {
            return;
        }
        // 先把 creator（用户 id 字符串）解析出来，再整体清空。直接就地复用 operatorName
        // 会让「读自己刚写的半成品」变成隐式契约，后面谁加一行代码就错。
        List<Long> rowUserIds = new ArrayList<>(flows.size());
        Set<Long> distinctIds = new HashSet<>();
        for (ProjectIeFlowRespVO flow : flows) {
            Long userId = parseUserId(flow.getOperatorName());
            rowUserIds.add(userId);
            if (userId != null) {
                distinctIds.add(userId);
            }
            // 翻译不出来时留空（前端显示「—」），不退回一串雪花号 —— 那对用户没有意义
            flow.setOperatorName(null);
        }
        if (distinctIds.isEmpty()) {
            return;
        }
        Map<Long, String> nicknameMap = new HashMap<>();
        List<AdminUserRespDTO> users = adminUserApi.getUserList(distinctIds);
        if (users != null) {
            for (AdminUserRespDTO user : users) {
                if (user != null && user.getId() != null) {
                    nicknameMap.put(user.getId(), user.getNickname());
                }
            }
        }
        for (int i = 0; i < flows.size(); i++) {
            Long userId = rowUserIds.get(i);
            if (userId != null) {
                flows.get(i).setOperatorName(nicknameMap.get(userId));
            }
        }
    }

    /** creator 是 varchar，历史数据里可能有空串 / 脏值，解析失败就当没有经办人 */
    private static Long parseUserId(String creator) {
        if (!StringUtils.hasText(creator)) {
            return null;
        }
        try {
            return Long.valueOf(creator.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    // ==================== 部门收束 ====================

    /**
     * 把「前端想看的部门」收束成「当前登录人真正能看的部门列表」
     *
     * 与 PlanService.getPlanCostPage 完全一致的三分支，因为这两个页面是同一类：
     * 都是独立写的原生聚合 SQL，不走 selectPage，DeptScopeUtils.applyDeptScope
     * 那种「往 Wrapper 上挂条件」的写法用不上，只能自己算出 id 列表再交给 foreach。
     *
     *   - 超管（ALL）：传了部门 → 该部门及下级；没传 → 空列表 → SQL 不加条件（全租户）
     *   - 普通账号：一律「本部门 + 所有下级」，传范围外的部门被静默收束回自己的子树
     *   - 未挂部门的账号：按 dept = 0 收束。不能退化成「不加条件」，
     *     否则「没配部门」反而成了权限最大的人
     */
    private List<Long> resolveDeptIds(Long requestDeptId) {
        Long scopeDeptId = DeptScopeUtils.resolveScopeDeptId(requestDeptId);
        if (scopeDeptId != null) {
            return DeptScopeUtils.getDescendantIdsCached(scopeDeptId);
        }
        return DeptScopeUtils.isSuperAdmin()
                ? List.of()
                : DeptScopeUtils.getDescendantIdsCached(0L);
    }

    /** 明细入口的归属校验：越权翻译成财务域自己的错误码，而不是泛化的参数错误 */
    private void assertProjectDept(Long dataDeptId) {
        try {
            DeptScopeUtils.assertSameDept(dataDeptId);
        } catch (IllegalArgumentException e) {
            throw exception(PROJECT_IE_NO_PERMISSION);
        }
    }

    // ==================== 数值工具 ====================

    /** 统一保留两位小数；null 记 0（合同额缺失时上游会再判断成「未定」，不是这里的事） */
    private static BigDecimal scale2(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 未回款 = 合同额 - 已回款
     *
     * 合同额为 0 时返回 null 而不是 -已回款：项目方案还没签约（或方案是草稿）时
     * 合同额就是 0，此时「未回款 -32000」是纯误导，页面应该显示「—」。
     */
    private static BigDecimal unreceived(BigDecimal contractAmount, BigDecimal receivedAmount) {
        if (contractAmount == null || contractAmount.compareTo(ZERO) <= 0) {
            return null;
        }
        return contractAmount.subtract(receivedAmount == null ? ZERO : receivedAmount);
    }

    /**
     * 回款率（百分比）
     *
     * 分母为 0 时返回 null —— 既不返回 0（会被读成「一分钱没收回」），
     * 也不让它抛 ArithmeticException（PG 的除零会报错，Java 的 BigDecimal.divide 会抛异常）。
     * 允许超过 100%：预收/多收是真实业务，页面会用另一种颜色表达，而不是截断成 100。
     */
    private static BigDecimal rate(BigDecimal receivedAmount, BigDecimal contractAmount) {
        if (contractAmount == null || contractAmount.compareTo(ZERO) <= 0) {
            return null;
        }
        BigDecimal received = receivedAmount == null ? ZERO : receivedAmount;
        return received.multiply(HUNDRED).divide(contractAmount, RATE_SCALE, RoundingMode.HALF_UP);
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
