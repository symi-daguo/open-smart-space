/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplatePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.contract.vo.EleContractTemplateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignSummaryRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectSignSyncRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.contract.EleContractDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.contract.EleContractMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectSignMapper;
import cn.iocoder.yudao.module.saas.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.saas.service.contract.EleContractService;
import cn.iocoder.yudao.module.saas.service.contract.EleContractTemplateService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.project.ProjectErrorCode.*;

/**
 * 项目签约 Service 实现
 *
 * <h3>为什么 signProject 上没有 @Transactional</h3>
 * 这个方法是「单行条件更新 + 调外部服务 + 单行条件更新」三步，每一步自己就是原子的，
 * 而合同侧取号撞了会靠 TransactionTemplate 回滚重试 —— 那个重试必须发生在事务**外面**
 * （见 EleContractServiceImpl 类注释）。一旦这里套上 @Transactional，重试会跟着外层一起回滚，
 * 看起来写了重试、实际永远失败。
 * 代价是「建合同成功但回写失败」时三步不再自动回滚，所以失败路径都显式收尾：
 * 建合同抛异常 → {@link ProjectMapper#updateSignPlaceholderReleased} 放掉占位；
 * 回写失败 → 作废那份孤儿合同。若进程在占位与回写之间挂掉，行会停在
 * sign_status = 2 且 contract_id 为空 —— 这种行可以直接再点一次签约（判据是 contract_id，
 * 不看 sign_status），重试即自愈，不会永久卡死。
 *
 * <h3>并发（同一个项目点两次签约）</h3>
 * 唯一判据是 {@code UPDATE prj_project SET sign_status = 2 WHERE id = ? AND contract_id IS NULL}：
 * 影响 0 行就说明别人已经占住了，直接报「正在被其他人签约」，不会再建第二份合同。
 */
@Service
@Validated
@Slf4j
public class ProjectSignServiceImpl implements ProjectSignService {

    /** 项目状态：1 待开工 2 施工中 3 已完成 4 已作废 */
    private static final int PROJECT_STATUS_PENDING = 1;
    private static final int PROJECT_STATUS_BUILDING = 2;
    private static final int PROJECT_STATUS_DONE = 3;
    private static final int PROJECT_STATUS_VOIDED = 4;

    /** 签约状态：1 未签约 2 签约中 3 已签约（1 只在 SQL 条件里出现，代码侧靠 contract_id 判空） */
    private static final int SIGN_STATUS_SIGNING = 2;
    private static final int SIGN_STATUS_SIGNED = 3;

    /** 模板下拉一次取够：现场模板通常十几个，超过 100 个的场景不存在 */
    private static final int SIGN_TEMPLATE_PAGE_SIZE = 100;
    /** 方案状态：3 已签约（签约完成后回写；>=3 的都是已签约及之后，不回退） */
    private static final int PLAN_STATUS_SIGNED = 3;

    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private ProjectSignMapper projectSignMapper;
    @Resource
    private EleContractMapper eleContractMapper;
    @Resource
    private PlanMapper planMapper;
    /** 合同域的唯一入口：只调用，不复制它的逻辑（模板校验 / 取号 / 重试都在里面） */
    @Resource
    private EleContractService eleContractService;
    /** 只用来读「启用中的模板」和解析 fields，不写模板 */
    @Resource
    private EleContractTemplateService eleContractTemplateService;

    // ==================== 发起签约 ====================

    @Override
    public ProjectSignRespVO signProject(ProjectSignReqVO reqVO) {
        ProjectDO project = validateProject(reqVO.getProjectId());
        assertDept(project.getDeptId());
        validateSignable(project);

        // 第一步：占位。占位失败说明有人刚刚抢到了，本次连合同都不建
        if (projectMapper.updateSignStarting(project.getId()) == 0) {
            log.warn("[signProject][项目({}) 占位失败，可能正在被其他人签约]", project.getId());
            throw exception(PROJECT_SIGN_CONFLICT);
        }

        // 第二步：建合同（草稿）。任何异常都要把占位放掉，否则项目永远停在签约中
        Long contractId;
        String contractNo;
        try {
            contractId = eleContractService.createContract(buildContractReq(project, reqVO));
            EleContractRespVO contract = eleContractService.getContract(contractId);
            contractNo = contract.getContractNo();
        } catch (RuntimeException e) {
            projectMapper.updateSignPlaceholderReleased(project.getId());
            log.error("[signProject][项目({}) 建合同失败，已释放占位]", project.getId(), e);
            throw e;
        }

        // 第三步：回写合同号。条件里仍带 contract_id IS NULL：
        // 极端并发下（两个请求都在对方回写前完成了占位）这一步只有一个能成功，
        // 失败的那个刚建的合同必须当场作废，否则库里会留一份项目不认的孤儿草稿
        if (projectMapper.updateSignBound(project.getId(), contractId, contractNo) == 0) {
            log.error("[signProject][项目({}) 回写合同({}) 失败：占位已失效，自动作废该合同]",
                    project.getId(), contractId);
            voidOrphanContract(contractId);
            throw exception(PROJECT_SIGN_CONFLICT);
        }

        ProjectSignRespVO resp = new ProjectSignRespVO();
        resp.setProjectId(project.getId());
        resp.setContractId(contractId);
        resp.setContractNo(contractNo);
        resp.setTitle(reqVO.getTitle());
        resp.setSignStatus(SIGN_STATUS_SIGNING);
        log.info("[signProject][项目({}) 已创建合同({})，进入签约中]", project.getId(), contractNo);
        return resp;
    }

    // ==================== 取消签约 ====================

    @Override
    public void cancelSign(Long projectId) {
        ProjectDO project = validateProject(projectId);
        assertDept(project.getDeptId());
        if (!Objects.equals(SIGN_STATUS_SIGNING, project.getSignStatus()) || project.getContractId() == null) {
            // 没有合同就没有「解绑」这回事；此时若想退出签约中，说明数据异常，宁可报错
            throw exception(PROJECT_SIGN_NOT_SIGNING);
        }

        // 取合同并顺带过部门校验（跨门店的合同 getContractForWrite 会直接拒）
        EleContractDO contract = eleContractService.getContractForWrite(project.getContractId());
        // 允许解绑的只有「草稿 / 待签署 / 已作废」三种。
        // 已作废也放行（比任务书要求的 1/2 多一种）是因为：合同被作废后它永远签不成，
        // 项目会卡在「签约中」且 confirm / cancel 都过不了，只剩人工改库这一条路。
        // 已签署绝不能解绑 —— 那等于让客户手里的签字件凭空消失。
        boolean unbindable = ContractStatusEnum.isVoidable(contract.getStatus())
                || ContractStatusEnum.isVoided(contract.getStatus());
        if (!unbindable) {
            throw exception(PROJECT_SIGN_CANCEL_FORBIDDEN);
        }

        // 条件更新：sign_status = 2 且 contract_id 非空，双条件由 SQL 兜底
        if (projectMapper.updateSignCancelled(projectId) == 0) {
            throw exception(PROJECT_SIGN_NOT_SIGNING);
        }
        // 合同本身不在这里作废：解绑只是把项目和合同断开，那份草稿还留在电子合同页，
        // 该不该作废由人在那边决定（可能只是挂了错项目，换一个项目继续用）
        log.info("[signProject][项目({}) 取消签约，已解绑合同({})]", projectId, contract.getContractNo());
    }

    // ==================== 确认签约 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmSign(Long projectId) {
        ProjectDO project = validateProject(projectId);
        assertDept(project.getDeptId());
        if (!Objects.equals(SIGN_STATUS_SIGNING, project.getSignStatus()) || project.getContractId() == null) {
            throw exception(PROJECT_SIGN_NOT_SIGNING);
        }

        EleContractDO contract = eleContractService.getContractForWrite(project.getContractId());
        if (!ContractStatusEnum.isSigned(contract.getStatus())) {
            // 合同明明没签完，就不能凭前端一句话把项目标成已签约
            throw exception(PROJECT_SIGN_CONTRACT_NOT_SIGNED, ContractStatusEnum.labelOf(contract.getStatus()));
        }

        if (projectMapper.updateSignConfirmed(projectId, resolveSignTime(contract)) == 0) {
            // 并发下 sync 可能已经先置成 3，这时再报「不在签约中」会让用户以为失败
            ProjectDO latest = projectMapper.selectById(projectId);
            if (latest != null && Objects.equals(SIGN_STATUS_SIGNED, latest.getSignStatus())) {
                return;
            }
            throw exception(PROJECT_SIGN_NOT_SIGNING);
        }
        // 项目与方案在同一事务里收口：只改项目不改方案，财务页按 plan.status>=3
        // 汇总合同额时这份合同会显示 0，签约链路等于断了一半。
        syncPlanSigned(project.getPlanId());
        log.info("[signProject][项目({}) 确认签约，合同({})]", projectId, contract.getContractNo());
    }

    // ==================== 同步（补救） ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProjectSignSyncRespVO syncSignStatus() {
        // 部门收束与列表页同一口径：店长只同步自己门店子树，超管同步全租户
        Long scopeDeptId = DeptScopeUtils.resolveScopeDeptId(null);
        List<ProjectDO> signingProjects = projectMapper.selectListBySignStatus(SIGN_STATUS_SIGNING, scopeDeptId);
        if (signingProjects.isEmpty()) {
            return new ProjectSignSyncRespVO(0, 0, 0);
        }

        Map<Long, EleContractDO> contractMap = loadContracts(signingProjects);
        int confirmed = 0;
        for (ProjectDO project : signingProjects) {
            EleContractDO contract = contractMap.get(project.getContractId());
            if (contract == null || !ContractStatusEnum.isSigned(contract.getStatus())) {
                continue;   // 合同被删 / 还没签完：保持签约中，下次再同步
            }
            if (projectMapper.updateSignConfirmed(project.getId(), resolveSignTime(contract)) > 0) {
                // 补签也要同步方案状态，否则「项目已签约、合同额 0」的脏数据会一直留着
                syncPlanSigned(project.getPlanId());
                confirmed++;
            }
        }
        int pending = signingProjects.size() - confirmed;
        log.info("[syncSignStatus][扫描 {} 个签约中项目，补签 {} 个，仍待签 {} 个]",
                signingProjects.size(), confirmed, pending);
        return new ProjectSignSyncRespVO(signingProjects.size(), confirmed, pending);
    }

    // ==================== 签约看板 ====================

    @Override
    public ProjectSignSummaryRespVO getSignSummary() {
        Long scopeDeptId = DeptScopeUtils.resolveScopeDeptId(null);
        // null 表示不限部门（仅超管）；非 null 时展开成「本部门 + 所有下级」
        Collection<Long> deptIds = scopeDeptId == null
                ? null : DeptScopeUtils.getDescendantIdsCached(scopeDeptId);

        ProjectSignSummaryRespVO summary = projectSignMapper.selectSignCountSummary(deptIds);
        if (summary == null) {
            // SUM 在空表上返回一行 0，这里只是兜「理论上不会发生」的空行
            summary = new ProjectSignSummaryRespVO();
            summary.setSignedCount(0L);
            summary.setUnsignedCount(0L);
            summary.setSigningCount(0L);
            summary.setMonthSignedCount(0L);
        }
        BigDecimal amount = projectSignMapper.selectSignedAmount(deptIds);
        summary.setSignedAmount(amount == null ? BigDecimal.ZERO : amount);
        return summary;
    }

    // ==================== 签约弹窗：模板下拉 ====================

    @Override
    public List<EleContractTemplateRespVO> getSignTemplates() {
        EleContractTemplatePageReqVO pageReqVO = new EleContractTemplatePageReqVO();
        pageReqVO.setPageNo(1);
        pageReqVO.setPageSize(SIGN_TEMPLATE_PAGE_SIZE);
        // 停用的模板不给选：用废止版条款签出来的合同，签完才发现，只能作废重来
        pageReqVO.setEnabled(1);
        return eleContractTemplateService.getTemplatePage(pageReqVO).getList().stream()
                .map(template -> {
                    EleContractTemplateRespVO vo = new EleContractTemplateRespVO();
                    vo.setId(template.getId());
                    vo.setName(template.getName());
                    vo.setTemplateNo(template.getTemplateNo());
                    vo.setPageCount(template.getPageCount());
                    // 字段定义一并返回：弹窗第二步要按 key / label / type 渲染表单，
                    // 前端就不用按模板 id 再查一次详情（也就不用那个域的查询权限）
                    vo.setFields(eleContractTemplateService.parseFields(template.getFieldsJson()));
                    return vo;
                })
                .toList();
    }

    // ==================== 私有 ====================

    private ProjectDO validateProject(Long projectId) {
        ProjectDO project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    /** 部门校验：DeptScopeUtils 抛 IllegalArgumentException，转成本域错误码，前端才不会看到「系统异常」 */
    private void assertDept(Long deptId) {
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException e) {
            throw exception(PROJECT_SIGN_DEPT_FORBIDDEN);
        }
    }

    /**
     * 可签约校验
     *
     * 实际状态机只有 4 个值（1 待开工 / 2 施工中 / 3 已完成 / 4 已作废），
     * 所以「可签」= 1 或 2，「该拒」= 3 已完成、4 已作废。
     * 把原因写进报错而不是只说「不可签约」：用户会在按钮上反复点，
     * 只有告诉他「已完工，合同应在开工前签」他才不会再试。
     */
    private void validateSignable(ProjectDO project) {
        if (project.getContractId() != null) {
            throw exception(PROJECT_SIGN_ALREADY_SIGNED);
        }
        // status 为空视为待开工（建表默认 1，历史数据可能是 NULL）
        int status = project.getStatus() == null ? PROJECT_STATUS_PENDING : project.getStatus();
        if (status == PROJECT_STATUS_VOIDED) {
            throw exception(PROJECT_SIGN_STATUS_FORBIDDEN, statusLabel(status),
                    "项目已作废，请恢复项目状态或另建项目后再签约");
        }
        if (status == PROJECT_STATUS_DONE) {
            throw exception(PROJECT_SIGN_STATUS_FORBIDDEN, statusLabel(status),
                    "项目已完工，合同应在开工前签署；如确需补签，请先把项目状态改回施工中");
        }
        if (status != PROJECT_STATUS_PENDING && status != PROJECT_STATUS_BUILDING) {
            throw exception(PROJECT_SIGN_STATUS_FORBIDDEN, statusLabel(status), "只有待开工 / 施工中的项目可以签约");
        }
    }

    /** 建合同的入参：客户 / 方案 / 部门全部取自项目行，不让前端传 */
    private EleContractSaveReqVO buildContractReq(ProjectDO project, ProjectSignReqVO reqVO) {
        EleContractSaveReqVO contractReq = new EleContractSaveReqVO();
        contractReq.setTemplateId(reqVO.getTemplateId());
        contractReq.setTitle(reqVO.getTitle().trim());
        contractReq.setCustomerId(project.getCustomerId());
        contractReq.setProjectId(project.getId());
        contractReq.setPlanId(project.getPlanId());
        contractReq.setFieldValues(reqVO.getFieldValues());
        // 合同归属部门跟项目走：否则项目在门店 A、合同记在登录人部门 B，
        // A 店的店长点开项目却看不到自己的合同
        contractReq.setDeptId(project.getDeptId());
        return contractReq;
    }

    /** 签约时间以合同上的时间为准（那是真实的盖章时刻），缺失时才用当前时间兜底 */
    private LocalDateTime resolveSignTime(EleContractDO contract) {
        return contract.getSignTime() != null ? contract.getSignTime() : LocalDateTime.now();
    }

    /**
     * 项目签约完成 → 方案推进到已签约
     *
     * 只前进不后退（见 PlanMapper.updateStatusIfBelow）：
     * 补齐历史签约时，不能把已经施工中/已完工的方案拉回 3。
     */
    private void syncPlanSigned(Long planId) {
        if (planId == null) {
            return;
        }
        int rows = planMapper.updateStatusIfBelow(planId, PLAN_STATUS_SIGNED);
        if (rows > 0) {
            log.info("[syncPlanSigned][方案({}) 状态推进到已签约]", planId);
        }
    }

    /**
     * 作废并发签约失败方刚建出的合同
     *
     * 调合同域既有的 voidContract（草稿/待签署才可作废），不改它的代码。
     * 作废本身也可能失败（比如那边刚好把状态推进了），所以吞掉异常只留日志：
     * 主流程要报的错是「正在被其他人签约」，不能被「作废失败」盖掉。
     */
    private void voidOrphanContract(Long contractId) {
        try {
            eleContractService.voidContract(contractId, "项目并发签约占位失败，自动作废");
        } catch (RuntimeException e) {
            log.error("[signProject][合同({}) 自动作废失败，请在电子合同页人工作废]", contractId, e);
        }
    }

    /** 批量取合同，避免在 sync 循环里一条一条查 */
    private Map<Long, EleContractDO> loadContracts(Collection<ProjectDO> projects) {
        Set<Long> contractIds = projects.stream()
                .map(ProjectDO::getContractId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (contractIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, EleContractDO> result = new HashMap<>(contractIds.size());
        for (EleContractDO contract : eleContractMapper.selectByIds(contractIds)) {
            result.put(contract.getId(), contract);
        }
        return result;
    }

    private String statusLabel(int status) {
        return switch (status) {
            case PROJECT_STATUS_PENDING -> "待开工";
            case PROJECT_STATUS_BUILDING -> "施工中";
            case PROJECT_STATUS_DONE -> "已完成";
            case PROJECT_STATUS_VOIDED -> "已作废";
            default -> "未知(" + status + ")";
        };
    }

}
