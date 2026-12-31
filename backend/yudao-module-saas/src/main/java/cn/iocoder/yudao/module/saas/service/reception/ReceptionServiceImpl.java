/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.reception;

import cn.hutool.core.util.DesensitizedUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.*;
import cn.iocoder.yudao.module.saas.dal.dataobject.ai.AiCapabilityConfigDO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionTranscriptDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.RequirementDO;
import cn.iocoder.yudao.module.saas.dal.mysql.ai.AiCapabilityConfigMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.ReceptionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.ReceptionTranscriptMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.RequirementMapper;
import cn.iocoder.yudao.module.saas.service.customer.CustomerOverviewService;
import cn.iocoder.yudao.module.saas.service.customer.QaArchiveService;
import cn.iocoder.yudao.module.saas.service.plan.PlanService;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.saas.util.RequirementRoomParser;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.annotation.Validated;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import java.math.BigDecimal;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.CUSTOMER_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_CONFLICT;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.REQUIREMENT_NOT_CONFIRMED;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.REQUIREMENT_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.REQUIREMENT_PLAN_DRAFT_CUSTOMER_MISSING;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.REQUIREMENT_PLAN_DRAFT_DELETED;

@Service
@Validated
@Slf4j
public class ReceptionServiceImpl implements ReceptionService {

    private static final int MAX_AUDIO_BYTES = 20 * 1024 * 1024;
    private static final String[] STATUS_LABELS = {"待跟进", "跟进中", "已转方案", "已成交", "已流失"};
    private static final String[] REQUIREMENT_LABELS = {"草稿", "已确认", "已作废"};
    private static final String[] TRANSCRIPT_LABELS = {"待校对", "已校对", "转写失败"};
    private static final int PLAN_DRAFT_MAX_ATTEMPTS = 3;
    private static final int RECEPTION_STATUS_PLAN = 2;
    private static final String PERM_CUSTOMER_UPDATE = "saas:customer:update";
    private static final String PERM_PLAN_CREATE = "saas:plan:create";

    @Resource private ReceptionMapper receptionMapper;
    @Resource private RequirementMapper requirementMapper;
    @Resource private ReceptionTranscriptMapper transcriptMapper;
    @Resource private ReceptionReviewService reviewService;
    @Resource private CustomerMapper customerMapper;
    @Resource private CustomerOverviewService customerOverviewService;
    @Resource private AiCapabilityConfigMapper aiCapabilityConfigMapper;
    @Resource private ProjectService projectService;
    @Resource private QaArchiveService qaArchiveService;
    @Resource private PlanService planService;
    @Resource private PlanMapper planMapper;
    @Resource private SecurityFrameworkService securityFrameworkService;
    @Resource private PlatformTransactionManager transactionManager;

    // ==================== 接待登记 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReception(ReceptionSaveReqVO reqVO) {
        validateReception(reqVO);
        ReceptionDO entity = BeanUtils.toBean(reqVO, ReceptionDO.class);
        entity.setId(null);
        entity.setReceptionNo(generateNo());
        entity.setStatus(reqVO.getStatus() == null ? 0 : reqVO.getStatus());
        entity.setPriority(reqVO.getPriority() == null ? 1 : reqVO.getPriority());
        entity.setSource(StrUtil.blankToDefault(reqVO.getSource(), "到店"));
        if (entity.getOwnerUserId() == null) entity.setOwnerUserId(SecurityFrameworkUtils.getLoginUserId());
        if (entity.getDeptId() == null) entity.setDeptId(SecurityFrameworkUtils.getLoginUserDeptId());
        // 手机号自动匹配已有客户（同数据范围）：门店手机采集只填手机号即可自动挂到客户档案
        if (entity.getCustomerId() == null && StrUtil.isNotBlank(entity.getMobile())) {
            CustomerDO matched = matchCustomerByMobile(entity.getMobile(), entity.getDeptId());
            if (matched != null) {
                entity.setCustomerId(matched.getId());
                if (entity.getDeptId() == null) entity.setDeptId(matched.getDeptId());
            }
        }
        ProjectDO project = null;
        if (entity.getProjectId() != null) {
            project = projectService.getProject(entity.getProjectId());
            if (project == null) throw invalidParamException("关联项目不存在");
            assertDept(project.getDeptId());
            if (entity.getCustomerId() == null && project.getCustomerId() != null) {
                entity.setCustomerId(project.getCustomerId());
            }
            if (entity.getDeptId() == null) entity.setDeptId(project.getDeptId());
        }
        if (entity.getCustomerId() != null) {
            CustomerDO customer = customerMapper.selectById(entity.getCustomerId());
            if (customer == null) throw invalidParamException("关联客户不存在");
            assertDept(customer.getDeptId());
            if (entity.getDeptId() == null) entity.setDeptId(customer.getDeptId());
            if (project != null && project.getCustomerId() != null
                    && !project.getCustomerId().equals(entity.getCustomerId())) {
                throw invalidParamException("关联项目与客户不匹配");
            }
        }
        receptionMapper.insert(entity);
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReception(ReceptionSaveReqVO reqVO) {
        if (reqVO.getId() == null) throw invalidParamException("接待编号不能为空");
        ReceptionDO existing = requireReception(reqVO.getId());
        validateReception(reqVO);
        ReceptionDO update = BeanUtils.toBean(reqVO, ReceptionDO.class);
        update.setId(existing.getId());
        update.setReceptionNo(existing.getReceptionNo());
        if (update.getStatus() == null) update.setStatus(existing.getStatus());
        if (update.getPriority() == null) update.setPriority(existing.getPriority());
        if (update.getSource() == null) update.setSource(existing.getSource());
        if (update.getOwnerUserId() == null) update.setOwnerUserId(existing.getOwnerUserId());
        if (update.getDeptId() == null) update.setDeptId(existing.getDeptId());
        receptionMapper.updateById(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReception(Long id) {
        requireReception(id);
        receptionMapper.deleteById(id);
        requirementMapper.delete(new LambdaQueryWrapperX<RequirementDO>().eq(RequirementDO::getReceptionId, id));
        transcriptMapper.delete(new LambdaQueryWrapperX<ReceptionTranscriptDO>().eq(ReceptionTranscriptDO::getReceptionId, id));
        reviewService.deleteByReceptionId(id);
    }

    @Override
    public ReceptionRespVO getReception(Long id) {
        ReceptionDO entity = requireReception(id);
        ReceptionRespVO vo = toResp(entity);
        RequirementDO requirement = requirementMapper.selectByReceptionId(id);
        if (requirement != null) vo.setRequirement(toRequirementResp(requirement));
        List<TranscriptRespVO> transcripts = getTranscripts(id);
        vo.setTranscripts(transcripts);
        vo.setTranscriptCount(transcripts.size());
        return vo;
    }

    @Override
    public PageResult<ReceptionRespVO> getReceptionPage(ReceptionPageReqVO reqVO) {
        PageResult<ReceptionDO> page = receptionMapper.selectPage(reqVO);
        List<ReceptionRespVO> list = new ArrayList<>(page.getList().size());
        for (ReceptionDO entity : page.getList()) {
            ReceptionRespVO vo = toResp(entity);
            RequirementDO req = requirementMapper.selectByReceptionId(entity.getId());
            vo.setRequirement(req == null ? null : toRequirementResp(req));
            vo.setTranscriptCount(transcriptMapper.selectCount(
                    new LambdaQueryWrapperX<ReceptionTranscriptDO>().eq(ReceptionTranscriptDO::getReceptionId, entity.getId())).intValue());
            list.add(vo);
        }
        return new PageResult<>(list, page.getTotal());
    }

    @Override
    public ReceptionStatsRespVO getStats(Long deptId) {
        LambdaQueryWrapperX<ReceptionDO> base = new LambdaQueryWrapperX<>();
        DeptScopeUtils.applyDeptScope(base, ReceptionDO::getDeptId, deptId);
        ReceptionStatsRespVO vo = new ReceptionStatsRespVO();
        vo.setTotal(receptionMapper.selectCount(base));
        vo.setPending(countStatus(deptId, 0));
        vo.setFollowing(countStatus(deptId, 1));
        vo.setConvertedToPlan(countStatus(deptId, 2));
        vo.setWon(countStatus(deptId, 3));
        vo.setLost(countStatus(deptId, 4));
        vo.setRequirementDraft(requirementMapper.selectCount(
                new LambdaQueryWrapperX<RequirementDO>().eq(RequirementDO::getConfirmStatus, 0)));
        vo.setRequirementConfirmed(requirementMapper.selectCount(
                new LambdaQueryWrapperX<RequirementDO>().eq(RequirementDO::getConfirmStatus, 1)));
        return vo;
    }

    // ==================== 需求确认单 ====================

    @Override
    public RequirementRespVO getRequirement(Long receptionId) {
        requireReception(receptionId);
        RequirementDO entity = requirementMapper.selectByReceptionId(receptionId);
        return entity == null ? null : toRequirementResp(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RequirementRespVO saveRequirement(RequirementSaveReqVO reqVO) {
        ReceptionDO reception = requireReception(reqVO.getReceptionId());
        if (reqVO.getBudgetMin() != null && reqVO.getBudgetMax() != null
                && reqVO.getBudgetMin().compareTo(reqVO.getBudgetMax()) > 0) {
            throw invalidParamException("预算下限不能高于预算上限");
        }
        RequirementDO existing = requirementMapper.selectByReceptionId(reqVO.getReceptionId());
        if (reqVO.getId() != null && existing != null && !Objects.equals(reqVO.getId(), existing.getId())) {
            throw invalidParamException("需求确认单与接待记录不匹配");
        }
        RequirementDO entity = BeanUtils.toBean(reqVO, RequirementDO.class);
        if (existing != null) {
            entity.setId(existing.getId());
            // 方案草稿关联只由生成接口维护，保存需求单不得覆盖或清空
            entity.setPlanId(existing.getPlanId());
        } else {
            entity.setId(null);
        }
        if (entity.getCustomerId() == null) entity.setCustomerId(reception.getCustomerId());
        int status = reqVO.getConfirmStatus() == null ? 0 : reqVO.getConfirmStatus();
        if (status < 0 || status > 2) throw invalidParamException("需求确认状态不合法");
        entity.setConfirmStatus(status);
        if (status == 1) {
            entity.setConfirmedTime(existing != null && existing.getConfirmStatus() != null && existing.getConfirmStatus() == 1 && existing.getConfirmedTime() != null
                    ? existing.getConfirmedTime() : LocalDateTime.now());
            entity.setConfirmedBy(SecurityFrameworkUtils.getLoginUserId());
            if (reception.getStatus() != null && reception.getStatus() < 1) {
                ReceptionDO upd = new ReceptionDO();
                upd.setId(reception.getId());
                upd.setStatus(1);
                receptionMapper.updateById(upd);
            }
        } else {
            entity.setConfirmedTime(null);
            entity.setConfirmedBy(null);
        }
        if (existing == null) {
            requirementMapper.insert(entity);
        } else {
            requirementMapper.updateById(entity);
            if (status != 1) {
                requirementMapper.update(null, new LambdaUpdateWrapper<RequirementDO>()
                        .eq(RequirementDO::getId, existing.getId())
                        .set(RequirementDO::getConfirmedTime, null)
                        .set(RequirementDO::getConfirmedBy, null));
            }
        }
        return toRequirementResp(requirementMapper.selectByReceptionId(reqVO.getReceptionId()));
    }

    // ==================== 需求确认单 → 方案草稿 ====================

    @Override
    public RequirementPlanDraftRespVO generatePlanDraft(Long requirementId, boolean force) {
        checkPlanDraftPermission();
        if (requirementId == null) {
            throw exception(REQUIREMENT_NOT_EXISTS);
        }
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        for (int attempt = 1; ; attempt++) {
            try {
                return template.execute(status -> doGeneratePlanDraft(requirementId, force));
            } catch (DuplicateKeyException e) {
                if (attempt >= PLAN_DRAFT_MAX_ATTEMPTS) {
                    log.error("[generatePlanDraft][方案号连续 {} 次冲突] requirementId={}", attempt, requirementId);
                    throw exception(PLAN_NO_CONFLICT);
                }
                log.warn("[generatePlanDraft][方案号冲突，重试第 {} 次] requirementId={}", attempt, requirementId);
            }
        }
    }

    private void checkPlanDraftPermission() {
        if (securityFrameworkService == null
                || !securityFrameworkService.hasPermission(PERM_CUSTOMER_UPDATE)
                || !securityFrameworkService.hasPermission(PERM_PLAN_CREATE)) {
            throw new AccessDeniedException("生成方案草稿需要客户更新与方案创建权限");
        }
    }

    /**
     * 在单个短事务内完成：锁定需求单 → 复用/新建方案草稿 → 回写 plan_id 与接待状态。
     * 同一需求的并发生成会因 {@code SELECT ... FOR UPDATE} 串行化，后到者读到已回写的 plan_id 直接复用。
     */
    private RequirementPlanDraftRespVO doGeneratePlanDraft(Long requirementId, boolean force) {
        RequirementDO requirement = requirementMapper.selectByIdForUpdate(requirementId);
        if (requirement == null) {
            throw exception(REQUIREMENT_NOT_EXISTS);
        }
        if (requirement.getConfirmStatus() == null || requirement.getConfirmStatus() != 1) {
            throw exception(REQUIREMENT_NOT_CONFIRMED);
        }
        ReceptionDO reception = requirement.getReceptionId() == null ? null
                : receptionMapper.selectById(requirement.getReceptionId());
        if (reception == null) {
            throw invalidParamException("接待记录不存在");
        }
        assertDept(reception.getDeptId());

        Long customerId = resolvePlanDraftCustomerId(requirement, reception);
        if (customerId == null) {
            throw exception(REQUIREMENT_PLAN_DRAFT_CUSTOMER_MISSING);
        }
        CustomerDO customer = customerMapper.selectById(customerId);
        if (customer == null) {
            throw exception(CUSTOMER_NOT_EXISTS);
        }
        assertDept(customer.getDeptId());

        if (requirement.getPlanId() != null) {
            PlanDO linked = planMapper.selectById(requirement.getPlanId());
            if (linked != null) {
                if (!Objects.equals(linked.getCustomerId(), customerId)) {
                    throw invalidParamException("关联方案草稿与客户不匹配");
                }
                assertPlanScope(linked.getDeptId());
                int receptionStatus = linkRequirementToPlan(requirement, reception, customerId, linked.getId());
                return toPlanDraftResp(requirement, reception, customerId, linked, true, receptionStatus);
            }
            if (!force) {
                throw exception(REQUIREMENT_PLAN_DRAFT_DELETED);
            }
        }

        String projectName = resolveDraftProjectName(reception, customerId);
        String planName = buildDraftPlanName(customer, reception, projectName);
        String description = buildRequirementPlanDescription(requirement);
        List<String> roomNames = RequirementRoomParser.parse(requirement.getRooms(), requirement.getHouseType());
        Long planDeptId = reception.getDeptId() != null ? reception.getDeptId()
                : customer.getDeptId() != null ? customer.getDeptId()
                : SecurityFrameworkUtils.getLoginUserDeptId();
        PlanDO created = planService.createDraftPlan(customerId, planDeptId, projectName, planName, description, roomNames);
        int receptionStatus = linkRequirementToPlan(requirement, reception, customerId, created.getId());
        return toPlanDraftResp(requirement, reception, customerId, created, false, receptionStatus);
    }

    private Long resolvePlanDraftCustomerId(RequirementDO requirement, ReceptionDO reception) {
        Long reqCustomerId = requirement.getCustomerId();
        Long recCustomerId = reception.getCustomerId();
        if (reqCustomerId != null && recCustomerId != null && !Objects.equals(reqCustomerId, recCustomerId)) {
            throw invalidParamException("需求确认单与接待记录关联客户不一致");
        }
        return reqCustomerId != null ? reqCustomerId : recCustomerId;
    }

    private void assertPlanScope(Long deptId) {
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException ex) {
            throw exception(PLAN_NO_PERMISSION);
        }
    }

    private int linkRequirementToPlan(RequirementDO requirement, ReceptionDO reception, Long customerId, Long planId) {
        RequirementDO reqUpd = new RequirementDO();
        reqUpd.setId(requirement.getId());
        boolean needReqUpdate = false;
        if (!Objects.equals(requirement.getPlanId(), planId)) {
            reqUpd.setPlanId(planId);
            needReqUpdate = true;
        }
        if (!Objects.equals(requirement.getCustomerId(), customerId)) {
            reqUpd.setCustomerId(customerId);
            needReqUpdate = true;
        }
        if (needReqUpdate) {
            requirementMapper.updateById(reqUpd);
        }

        ReceptionDO recUpd = new ReceptionDO();
        recUpd.setId(reception.getId());
        boolean needRecUpdate = false;
        int receptionStatus = reception.getStatus() == null ? RECEPTION_STATUS_PLAN : reception.getStatus();
        if (receptionStatus < RECEPTION_STATUS_PLAN) {
            receptionStatus = RECEPTION_STATUS_PLAN;
            recUpd.setStatus(receptionStatus);
            needRecUpdate = true;
        }
        if (reception.getCustomerId() == null) {
            recUpd.setCustomerId(customerId);
            needRecUpdate = true;
        }
        if (needRecUpdate) {
            receptionMapper.updateById(recUpd);
        }
        return receptionStatus;
    }

    private String resolveDraftProjectName(ReceptionDO reception, Long customerId) {
        if (reception.getProjectId() == null) {
            return null;
        }
        try {
            ProjectDO project = projectService.getProject(reception.getProjectId());
            if (project == null || StrUtil.isBlank(project.getName())) {
                return null;
            }
            if (project.getCustomerId() != null && !Objects.equals(project.getCustomerId(), customerId)) {
                return null;
            }
            DeptScopeUtils.assertSameDept(project.getDeptId());
            return project.getName().trim();
        } catch (Exception ex) {
            log.warn("[generatePlanDraft][读取关联项目失败，按无项目生成] projectId={} err={}",
                    reception.getProjectId(), ex.getMessage());
            return null;
        }
    }

    private static String buildDraftPlanName(CustomerDO customer, ReceptionDO reception, String projectName) {
        String customerName = StrUtil.blankToDefault(customer.getName(),
                StrUtil.blankToDefault(reception.getCustomerName(), "客户")).trim();
        StringBuilder prefix = new StringBuilder(customerName);
        if (StrUtil.isNotBlank(projectName)) {
            prefix.append(" · ").append(projectName.trim());
        }
        String suffix = " · 需求确认方案草稿";
        String value = prefix + suffix;
        if (value.length() <= 128) {
            return value;
        }
        int maxPrefix = 128 - suffix.length();
        return maxPrefix > 0 ? prefix.substring(0, maxPrefix) + suffix : suffix.trim();
    }

    /**
     * 只把需求确认单里已有且非空的字段写入方案说明，不补写客户未确认的内容。
     */
    private static String buildRequirementPlanDescription(RequirementDO req) {
        List<String> lines = new ArrayList<>();
        lines.add("来源：接待需求确认单（已确认）");
        appendDescriptionLine(lines, "户型", req.getHouseType());
        if (req.getAreaSqm() != null) {
            appendDescriptionLine(lines, "面积", plainNumber(req.getAreaSqm()) + " ㎡");
        }
        appendDescriptionLine(lines, "房间清单", req.getRooms());
        appendDescriptionLine(lines, "风格偏好", req.getStylePref());
        appendDescriptionLine(lines, "智能重点", req.getSmartFocus());
        appendDescriptionLine(lines, "客户痛点", req.getPainPoints());
        appendDescriptionLine(lines, "必备项", req.getMustHave());
        appendDescriptionLine(lines, "排除项", req.getExcludeItems());
        String budget = formatBudget(req.getBudgetMin(), req.getBudgetMax());
        if (budget != null) {
            lines.add("预算：" + budget);
        }
        appendDescriptionLine(lines, "时间计划", req.getTimeline());
        String decision = formatDecision(req.getDecisionMaker(), req.getDecisionRole());
        if (decision != null) {
            lines.add("决策人 / 角色：" + decision);
        }
        appendDescriptionLine(lines, "备注", req.getRemark());
        return String.join("\n", lines);
    }

    private static void appendDescriptionLine(List<String> lines, String label, String value) {
        if (StrUtil.isNotBlank(value)) {
            lines.add(label + "：" + value.trim());
        }
    }

    private static String formatBudget(BigDecimal min, BigDecimal max) {
        if (min == null && max == null) {
            return null;
        }
        if (min != null && max != null) {
            return plainNumber(min) + " ~ " + plainNumber(max);
        }
        if (min != null) {
            return "不低于 " + plainNumber(min);
        }
        return "不高于 " + plainNumber(max);
    }

    private static String formatDecision(String decisionMaker, String decisionRole) {
        boolean hasMaker = StrUtil.isNotBlank(decisionMaker);
        boolean hasRole = StrUtil.isNotBlank(decisionRole);
        if (!hasMaker && !hasRole) {
            return null;
        }
        if (hasMaker && hasRole) {
            return decisionMaker.trim() + "（" + decisionRole.trim() + "）";
        }
        return hasMaker ? decisionMaker.trim() : decisionRole.trim();
    }

    private static String plainNumber(BigDecimal number) {
        return number.stripTrailingZeros().toPlainString();
    }

    private static RequirementPlanDraftRespVO toPlanDraftResp(RequirementDO requirement, ReceptionDO reception,
                                                              Long customerId, PlanDO plan, boolean reused,
                                                              int receptionStatus) {
        RequirementPlanDraftRespVO vo = new RequirementPlanDraftRespVO();
        vo.setPlanId(plan.getId());
        vo.setPlanNo(plan.getPlanNo());
        vo.setPlanName(plan.getName());
        vo.setReused(reused);
        vo.setPlanStatus(plan.getStatus() == null ? 1 : plan.getStatus());
        vo.setRequirementId(requirement.getId());
        vo.setReceptionId(reception.getId());
        vo.setCustomerId(customerId);
        vo.setReceptionStatus(receptionStatus);
        vo.setReceptionStatusLabel(statusLabel(receptionStatus));
        return vo;
    }

    // ==================== 接待转写 ====================

    @Override
    public List<TranscriptRespVO> getTranscripts(Long receptionId) {
        requireReception(receptionId);
        return transcriptMapper.selectListByReceptionId(receptionId).stream()
                .map(this::toTranscriptResp).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TranscriptRespVO transcribe(TranscriptTranscribeReqVO reqVO) {
        requireReception(reqVO.getReceptionId());
        ReceptionTranscriptDO record = new ReceptionTranscriptDO();
        record.setReceptionId(reqVO.getReceptionId());
        record.setProvider(StrUtil.blankToDefault(reqVO.getProvider(), "asr"));
        record.setAudioName(reqVO.getAudioName());
        record.setAudioUrl(reqVO.getAudioUrl());
        record.setSummary(reqVO.getSummary());
        record.setStatus(2);
        String audioUrl = reqVO.getAudioUrl();
        if (StrUtil.isBlank(audioUrl)) {
            record.setErrorMsg("未提供录音地址，可直接手工录入转写内容");
            transcriptMapper.insert(record);
            return toTranscriptResp(record);
        }
        AiCapabilityConfigDO config = aiCapabilityConfigMapper.selectByCapability(AiCapabilityConfigDO.CAPABILITY_ASR);
        if (!asrReady(config)) {
            record.setErrorMsg("语音转写服务未配置，请到 Agent 授权页配置 ASR，或手工录入转写内容");
            transcriptMapper.insert(record);
            return toTranscriptResp(record);
        }
        try {
            byte[] audio = downloadAudio(audioUrl);
            fillTranscribed(record, config, reqVO.getAudioName(), audio);
        } catch (Exception ex) {
            fillFailed(record, ex);
        }
        transcriptMapper.insert(record);
        return toTranscriptResp(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TranscriptRespVO transcribeUpload(Long receptionId, String audioName, String summary, String fileName, byte[] audioBytes) {
        requireReception(receptionId);
        ReceptionTranscriptDO record = new ReceptionTranscriptDO();
        record.setReceptionId(receptionId);
        record.setProvider("asr");
        record.setAudioName(StrUtil.maxLength(StrUtil.blankToDefault(audioName, fileName), 255));
        record.setSummary(StrUtil.maxLength(summary, 1000));
        record.setStatus(2);
        if (audioBytes == null || audioBytes.length == 0) {
            record.setErrorMsg("未收到音频文件内容");
            transcriptMapper.insert(record);
            return toTranscriptResp(record);
        }
        if (audioBytes.length > MAX_AUDIO_BYTES) {
            record.setErrorMsg("录音文件超过 20MB 限制");
            transcriptMapper.insert(record);
            return toTranscriptResp(record);
        }
        AiCapabilityConfigDO config = aiCapabilityConfigMapper.selectByCapability(AiCapabilityConfigDO.CAPABILITY_ASR);
        if (!asrReady(config)) {
            record.setErrorMsg("语音转写服务未配置，请到 Agent 授权页配置 ASR，或手工录入转写内容");
            transcriptMapper.insert(record);
            return toTranscriptResp(record);
        }
        try {
            fillTranscribed(record, config, StrUtil.blankToDefault(fileName, audioName), audioBytes);
        } catch (Exception ex) {
            fillFailed(record, ex);
        }
        transcriptMapper.insert(record);
        return toTranscriptResp(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TranscriptRespVO updateTranscript(TranscriptUpdateReqVO reqVO) {
        ReceptionTranscriptDO existing = transcriptMapper.selectById(reqVO.getId());
        if (existing == null) throw invalidParamException("转写记录不存在");
        requireReception(existing.getReceptionId());
        ReceptionTranscriptDO update = new ReceptionTranscriptDO();
        update.setId(existing.getId());
        update.setEditedTranscript(reqVO.getEditedTranscript().trim());
        if (reqVO.getSummary() != null) update.setSummary(reqVO.getSummary());
        update.setStatus(1);
        update.setErrorMsg("");
        transcriptMapper.updateById(update);
        return toTranscriptResp(transcriptMapper.selectById(existing.getId()));
    }

    @Override
    public void deleteTranscript(Long id) {
        ReceptionTranscriptDO existing = transcriptMapper.selectById(id);
        if (existing == null) return;
        requireReception(existing.getReceptionId());
        transcriptMapper.deleteById(id);
    }

    // ==================== 客户旅程 ====================

    @Override
    public CustomerJourneyRespVO getCustomerJourney(Long customerId) {
        CustomerOverviewRespVO overview = customerOverviewService.getCustomerOverview(customerId);
        CustomerJourneyRespVO vo = new CustomerJourneyRespVO();
        vo.setCustomerId(overview.getId());
        vo.setCustomerName(overview.getName());
        CustomerDO customer = customerMapper.selectById(customerId);
        vo.setPhoneMasked(customer == null ? null : DesensitizedUtil.mobilePhone(customer.getPhone()));
        List<CustomerJourneyRespVO.Item> items = new ArrayList<>();
        appendOverview(items, "plan", "方案", overview.getPlans());
        appendOverview(items, "contract", "合同", overview.getContracts());
        appendOverview(items, "project", "项目", overview.getProjects());
        appendOverview(items, "aftersale", "售后", overview.getAftersales());
        appendOverview(items, "device", "设备", overview.getDevices());

        List<ReceptionDO> receptions = receptionMapper.selectList(new LambdaQueryWrapperX<ReceptionDO>()
                .eq(ReceptionDO::getCustomerId, customerId).orderByDesc(ReceptionDO::getId));
        for (ReceptionDO r : receptions) {
            CustomerJourneyRespVO.Item ri = new CustomerJourneyRespVO.Item();
            ri.setType("reception"); ri.setTypeLabel("接待"); ri.setId(r.getId()); ri.setNo(r.getReceptionNo());
            ri.setTitle(r.getCustomerName()); ri.setStatusLabel(statusLabel(r.getStatus()));
            ri.setExtra(StrUtil.maxLength(StrUtil.blankToDefault(r.getDemand(), r.getSource()), 120));
            ri.setTime(r.getCreateTime()); items.add(ri);
            RequirementDO req = requirementMapper.selectByReceptionId(r.getId());
            if (req != null) {
                CustomerJourneyRespVO.Item qi = new CustomerJourneyRespVO.Item();
                qi.setType("requirement"); qi.setTypeLabel("需求确认"); qi.setId(req.getId()); qi.setNo(r.getReceptionNo());
                qi.setTitle(StrUtil.blankToDefault(req.getHouseType(), "需求确认单"));
                qi.setStatusLabel(requirementLabel(req.getConfirmStatus()));
                qi.setExtra(StrUtil.maxLength(req.getMustHave() != null ? req.getMustHave() : req.getSmartFocus(), 120));
                qi.setTime(req.getConfirmedTime() != null ? req.getConfirmedTime() : req.getUpdateTime()); items.add(qi);
            }
            for (ReceptionTranscriptDO t : transcriptMapper.selectListByReceptionId(r.getId())) {
                CustomerJourneyRespVO.Item ti = new CustomerJourneyRespVO.Item();
                ti.setType("transcript"); ti.setTypeLabel("接待转写"); ti.setId(t.getId()); ti.setNo(r.getReceptionNo());
                ti.setTitle(StrUtil.maxLength(StrUtil.blankToDefault(t.getSummary(), t.getAudioName() == null ? "接待转写" : t.getAudioName()), 60));
                ti.setStatusLabel(transcriptLabel(t.getStatus())); ti.setTime(t.getCreateTime()); items.add(ti);
            }
        }
        // 问答归档（站内助手 / MCP / 手工登记）：按客户落到时间线，项目负责人与门店长期可追溯
        try {
            for (QaArchiveRespVO qa : qaArchiveService.listByCustomer(customerId, 100)) {
                CustomerJourneyRespVO.Item ai = new CustomerJourneyRespVO.Item();
                ai.setType("qa"); ai.setTypeLabel("问答归档"); ai.setId(qa.getId());
                ai.setNo(qa.getSourceLabel());
                ai.setTitle(StrUtil.maxLength(StrUtil.blankToDefault(qa.getQuestion(), "问答归档"), 60));
                ai.setExtra(StrUtil.maxLength(StrUtil.blankToDefault(qa.getAnswer(), ""), 120));
                ai.setStatusLabel(qa.getSourceLabel());
                ai.setTime(qa.getCreateTime());
                items.add(ai);
            }
        } catch (Exception e) {
            log.warn("[getCustomerJourney] 读取问答归档失败 customerId={} err={}", customerId, e.getMessage());
        }
        items.sort(Comparator.comparing(CustomerJourneyRespVO.Item::getTime,
                Comparator.nullsLast(Comparator.reverseOrder())));
        vo.setItems(items);
        vo.setItemCount(items.size());
        return vo;
    }

    private void appendOverview(List<CustomerJourneyRespVO.Item> items, String type, String label,
                                List<CustomerOverviewRespVO.Item> source) {
        if (source == null) return;
        for (CustomerOverviewRespVO.Item s : source) {
            CustomerJourneyRespVO.Item i = new CustomerJourneyRespVO.Item();
            i.setType(type); i.setTypeLabel(label); i.setId(s.getId()); i.setNo(s.getNo()); i.setTitle(s.getTitle());
            i.setStatusLabel(s.getStatusLabel()); i.setAmount(s.getAmount()); i.setExtra(s.getExtra()); i.setTime(s.getTime());
            items.add(i);
        }
    }

    // ==================== ASR 适配 ====================

    private static boolean asrReady(AiCapabilityConfigDO config) {
        return config != null && Boolean.TRUE.equals(config.getEnabled()) && StrUtil.isNotBlank(config.getBaseUrl());
    }

    private void fillTranscribed(ReceptionTranscriptDO record, AiCapabilityConfigDO config,
                                 String fileName, byte[] audio) throws Exception {
        if (audio == null || audio.length == 0) throw new IllegalStateException("录音内容为空");
        if (audio.length > MAX_AUDIO_BYTES) throw new IllegalStateException("录音文件超过 20MB 限制");
        String text = callAsr(config, fileName, audio);
        record.setStatus(0);
        record.setTranscript(text);
        record.setProvider(StrUtil.blankToDefault(config.getProvider(), record.getProvider()));
        record.setErrorMsg(null);
    }

    private void fillFailed(ReceptionTranscriptDO record, Exception ex) {
        log.warn("[transcribe] ASR failed receptionId={} err={}", record.getReceptionId(), ex.getMessage());
        record.setStatus(2);
        record.setErrorMsg(StrUtil.maxLength("语音转写失败：" + StrUtil.blankToDefault(ex.getMessage(), "上游服务不可用"), 480));
    }

    /**
     * 调 OpenAI 兼容 ASR 端点（POST {baseUrl}/audio/transcriptions，multipart: model + file）。
     *
     * <p>AI 能力配置的 extraJson 支持 {"insecureTls": true}：本地离线 ASR 服务（digital-human-corpus）
     * 默认自签 HTTPS 证书，容器内经 host.docker.internal 访问时域名不在证书 SAN 中；
     * 只有显式开启该开关的连接才跳过证书/主机名校验，默认仍走 JDK 标准校验。
     */
    private String callAsr(AiCapabilityConfigDO config, String audioName, byte[] audio) throws Exception {
        String base = config.getBaseUrl().trim().replaceAll("/+$", "");
        String endpoint = base.endsWith("/audio/transcriptions") ? base : base + "/audio/transcriptions";
        String boundary = "----OSSASR" + UUID.randomUUID().toString().replace("-", "");
        String rawName = StrUtil.blankToDefault(audioName, "audio.wav");
        String fileName = rawName.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (!fileName.matches(".*[a-zA-Z0-9].*")) fileName = "audio" + fileName;
        if (fileName.startsWith(".")) fileName = "audio" + fileName;
        String model = StrUtil.blankToDefault(config.getModel(), "whisper-1");
        byte[] body = buildMultipart(boundary, model, fileName, audio);
        int timeoutMs = config.getTimeoutMs() == null ? 30000 : Math.min(120000, Math.max(1000, config.getTimeoutMs()));
        HttpURLConnection conn = openConnection(endpoint, timeoutMs, config);
        try {
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            if (StrUtil.isNotBlank(config.getApiKey())) {
                conn.setRequestProperty("Authorization", "Bearer " + config.getApiKey());
            }
            conn.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(body);
            }
            int status = conn.getResponseCode();
            String respBody = readBody(conn, status);
            if (status / 100 != 2) throw new IllegalStateException("上游返回 HTTP " + status);
            JSONObject json = JSONUtil.parseObj(respBody);
            String text = json.getStr("text");
            if (StrUtil.isBlank(text)) throw new IllegalStateException("上游响应缺少 text");
            return text.trim();
        } finally {
            conn.disconnect();
        }
    }

    private byte[] downloadAudio(String audioUrl) throws Exception {
        URI uri = URI.create(audioUrl);
        if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("录音地址仅支持 http/https");
        }
        HttpURLConnection conn = openConnection(audioUrl, 15000, null);
        try {
            conn.setRequestMethod("GET");
            int status = conn.getResponseCode();
            if (status / 100 != 2) throw new IllegalStateException("录音下载失败 HTTP " + status);
            byte[] audio;
            try (InputStream in = conn.getInputStream()) {
                audio = in.readNBytes(MAX_AUDIO_BYTES + 1);
            }
            if (audio.length == 0) throw new IllegalStateException("录音内容为空");
            if (audio.length > MAX_AUDIO_BYTES) throw new IllegalStateException("录音文件超过 20MB 限制");
            return audio;
        } finally {
            conn.disconnect();
        }
    }

    private HttpURLConnection openConnection(String url, int timeoutMs, AiCapabilityConfigDO config) throws Exception {
        URL u = URI.create(url).toURL();
        HttpURLConnection conn = (HttpURLConnection) u.openConnection();
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(timeoutMs);
        conn.setInstanceFollowRedirects(true);
        if (conn instanceof HttpsURLConnection https && insecureTls(config)) {
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{new X509TrustManager() {
                @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                @Override public void checkClientTrusted(X509Certificate[] chain, String authType) { }
                @Override public void checkServerTrusted(X509Certificate[] chain, String authType) { }
            }}, new SecureRandom());
            https.setSSLSocketFactory(ctx.getSocketFactory());
            https.setHostnameVerifier((hostname, session) -> true);
        }
        return conn;
    }

    private static boolean insecureTls(AiCapabilityConfigDO config) {
        if (config == null || StrUtil.isBlank(config.getExtraJson())) return false;
        try {
            return Boolean.TRUE.equals(JSONUtil.parseObj(config.getExtraJson()).getBool("insecureTls", false));
        } catch (Exception e) {
            return false;
        }
    }

    private static String readBody(HttpURLConnection conn, int status) throws Exception {
        InputStream in = status / 100 == 2 ? conn.getInputStream() : conn.getErrorStream();
        if (in == null) return "";
        try (InputStream stream = in) {
            return new String(stream.readNBytes(65536), StandardCharsets.UTF_8);
        }
    }

    private byte[] buildMultipart(String boundary, String model, String fileName, byte[] audio) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try {
            out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"model\"\r\n\r\n" + model + "\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName
                    + "\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(audio);
            out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toByteArray();
    }

    // ==================== 辅助 ====================

    private ReceptionDO requireReception(Long id) {
        ReceptionDO entity = id == null ? null : receptionMapper.selectById(id);
        if (entity == null) throw invalidParamException("接待记录不存在");
        assertDept(entity.getDeptId());
        return entity;
    }

    private void assertDept(Long deptId) {
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException ex) {
            throw invalidParamException(ex.getMessage());
        }
    }

    private void validateReception(ReceptionSaveReqVO reqVO) {
        if (StrUtil.isBlank(reqVO.getCustomerName())) throw invalidParamException("客户姓名不能为空");
        if (reqVO.getBudgetMin() != null && reqVO.getBudgetMax() != null
                && reqVO.getBudgetMin().compareTo(reqVO.getBudgetMax()) > 0) {
            throw invalidParamException("预算下限不能高于预算上限");
        }
        if (reqVO.getStatus() != null && (reqVO.getStatus() < 0 || reqVO.getStatus() > 4)) {
            throw invalidParamException("接待状态不合法");
        }
        if (reqVO.getCustomerId() != null) {
            CustomerDO customer = customerMapper.selectById(reqVO.getCustomerId());
            if (customer == null) throw invalidParamException("关联客户不存在");
            assertDept(customer.getDeptId());
        }
        if (reqVO.getProjectId() != null) {
            ProjectDO project = projectService.getProject(reqVO.getProjectId());
            if (project == null) throw invalidParamException("关联项目不存在");
            assertDept(project.getDeptId());
            if (reqVO.getCustomerId() != null && project.getCustomerId() != null
                    && !project.getCustomerId().equals(reqVO.getCustomerId())) {
                throw invalidParamException("关联项目与客户不匹配");
            }
        }
    }

    private CustomerDO matchCustomerByMobile(String mobile, Long preferredDeptId) {
        String m = mobile.trim();
        if (m.isEmpty()) return null;
        try {
            LambdaQueryWrapperX<CustomerDO> wrapper = new LambdaQueryWrapperX<CustomerDO>()
                    .eq(CustomerDO::getPhone, m);
            DeptScopeUtils.applyDeptScope(wrapper, CustomerDO::getDeptId, null);
            wrapper.orderByDesc(CustomerDO::getId).last("LIMIT 10");
            List<CustomerDO> candidates = customerMapper.selectList(wrapper);
            if (candidates == null || candidates.isEmpty()) return null;
            if (preferredDeptId != null) {
                for (CustomerDO c : candidates) {
                    if (preferredDeptId.equals(c.getDeptId())) return c;
                }
            }
            return candidates.get(0);
        } catch (Exception e) {
            log.warn("[matchCustomerByMobile] 手机号匹配客户失败，按未匹配处理: {}", e.getMessage());
            return null;
        }
    }

    private Long countStatus(Long deptId, int status) {
        LambdaQueryWrapperX<ReceptionDO> wrapper = new LambdaQueryWrapperX<ReceptionDO>().eq(ReceptionDO::getStatus, status);
        DeptScopeUtils.applyDeptScope(wrapper, ReceptionDO::getDeptId, deptId);
        return receptionMapper.selectCount(wrapper);
    }

    private String generateNo() {
        return "RC" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%04d", new Random().nextInt(10000));
    }

    private ReceptionRespVO toResp(ReceptionDO e) {
        ReceptionRespVO vo = BeanUtils.toBean(e, ReceptionRespVO.class);
        vo.setStatusLabel(statusLabel(e.getStatus()));
        if (e.getProjectId() != null) {
            try {
                ProjectDO p = projectService.getProject(e.getProjectId());
                if (p != null) vo.setProjectName(p.getName());
            } catch (Exception ex) {
                log.warn("[toResp] 读取关联项目失败 projectId={} err={}", e.getProjectId(), ex.getMessage());
            }
        }
        return vo;
    }

    private RequirementRespVO toRequirementResp(RequirementDO e) {
        RequirementRespVO vo = BeanUtils.toBean(e, RequirementRespVO.class);
        vo.setConfirmStatusLabel(requirementLabel(e.getConfirmStatus()));
        return vo;
    }

    private TranscriptRespVO toTranscriptResp(ReceptionTranscriptDO e) {
        TranscriptRespVO vo = BeanUtils.toBean(e, TranscriptRespVO.class);
        vo.setStatusLabel(transcriptLabel(e.getStatus()));
        return vo;
    }

    private static String statusLabel(Integer s) {
        return s != null && s >= 0 && s < STATUS_LABELS.length ? STATUS_LABELS[s] : "未知";
    }

    private static String requirementLabel(Integer s) {
        return s != null && s >= 0 && s < REQUIREMENT_LABELS.length ? REQUIREMENT_LABELS[s] : "未知";
    }

    private static String transcriptLabel(Integer s) {
        return s != null && s >= 0 && s < TRANSCRIPT_LABELS.length ? TRANSCRIPT_LABELS[s] : "未知";
    }
}