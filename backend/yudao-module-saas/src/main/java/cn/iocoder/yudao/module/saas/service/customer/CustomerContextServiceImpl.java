/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.hutool.core.util.DesensitizedUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.qa.QaArchiveRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionTranscriptDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.RequirementDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.ReceptionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.ReceptionTranscriptMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.RequirementMapper;
import cn.iocoder.yudao.module.saas.service.project.ProjectService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Slf4j
@Service
public class CustomerContextServiceImpl implements CustomerContextService {

    private static final int MAX_RECEPTIONS = 20;
    private static final int MAX_PROJECTS = 50;
    private static final int MAX_ARCHIVES = 20;
    private static final int PROMPT_RECEPTIONS = 3;
    private static final int PROMPT_TRANSCRIPT_CHARS = 300;
    private static final int PROMPT_ARCHIVES = 3;

    @Resource private CustomerMapper customerMapper;
    @Resource private ReceptionMapper receptionMapper;
    @Resource private ReceptionTranscriptMapper transcriptMapper;
    @Resource private RequirementMapper requirementMapper;
    @Resource private ProjectService projectService;
    @Resource private QaArchiveService qaArchiveService;

    @Override
    public CustomerDO locate(Long customerId, String mobile, String name) {
        if (customerId != null) {
            CustomerDO c = customerMapper.selectById(customerId);
            if (c == null) throw invalidParamException("客户不存在");
            assertDept(c.getDeptId());
            return c;
        }
        if (StrUtil.isNotBlank(mobile)) {
            LambdaQueryWrapperX<CustomerDO> q = new LambdaQueryWrapperX<>();
            q.eq(CustomerDO::getPhone, mobile.trim());
            DeptScopeUtils.applyDeptScope(q, CustomerDO::getDeptId, null);
            q.orderByDesc(CustomerDO::getId).last("LIMIT 5");
            List<CustomerDO> list = customerMapper.selectList(q);
            if (list != null && !list.isEmpty()) return list.get(0);
        }
        if (StrUtil.isNotBlank(name)) {
            LambdaQueryWrapperX<CustomerDO> q = new LambdaQueryWrapperX<>();
            q.like(CustomerDO::getName, name.trim());
            DeptScopeUtils.applyDeptScope(q, CustomerDO::getDeptId, null);
            q.orderByDesc(CustomerDO::getId).last("LIMIT 10");
            List<CustomerDO> list = customerMapper.selectList(q);
            if (list != null && !list.isEmpty()) {
                for (CustomerDO c : list) {
                    if (name.trim().equals(c.getName())) return c;
                }
                return list.get(0);
            }
        }
        return null;
    }

    @Override
    public Map<String, Object> buildContext(Long customerId) {
        CustomerDO c = locate(customerId, null, null);
        Map<String, Object> data = new LinkedHashMap<>();
        Map<String, Object> customer = new LinkedHashMap<>();
        customer.put("customerId", c.getId());
        customer.put("customerNo", c.getCustomerNo());
        customer.put("name", c.getName());
        customer.put("companyName", c.getCompanyName());
        customer.put("projectName", c.getProjectName());
        customer.put("phoneMasked", mask(c.getPhone()));
        customer.put("status", c.getStatus());
        customer.put("level", c.getLevel());
        customer.put("stage", c.getStage());
        customer.put("houseType", c.getHouseType());
        customer.put("areaSize", c.getAreaSize());
        customer.put("address", c.getAddress());
        customer.put("deptId", c.getDeptId());
        customer.put("ownerId", c.getOwnerId());
        customer.put("nextFollowTime", c.getNextFollowTime());
        customer.put("lastFollowTime", c.getLastFollowTime());
        data.put("customer", customer);

        List<Map<String, Object>> projects = loadProjects(c.getId());
        data.put("projects", projects);

        List<Map<String, Object>> receptions = new ArrayList<>();
        List<ReceptionDO> receptionRows = receptionMapper.selectList(new LambdaQueryWrapperX<ReceptionDO>()
                .eq(ReceptionDO::getCustomerId, c.getId())
                .orderByDesc(ReceptionDO::getId).last("LIMIT " + MAX_RECEPTIONS));
        for (ReceptionDO r : receptionRows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("receptionId", r.getId());
            row.put("receptionNo", r.getReceptionNo());
            row.put("customerId", r.getCustomerId());
            row.put("projectId", r.getProjectId());
            row.put("projectName", projectName(r.getProjectId()));
            row.put("customerName", r.getCustomerName());
            row.put("mobileMasked", mask(r.getMobile()));
            row.put("source", r.getSource());
            row.put("status", r.getStatus());
            row.put("statusLabel", statusLabel(r.getStatus()));
            row.put("budgetMin", r.getBudgetMin());
            row.put("budgetMax", r.getBudgetMax());
            row.put("houseType", r.getHouseType());
            row.put("areaSqm", r.getAreaSqm());
            row.put("decisionMaker", r.getDecisionMaker());
            row.put("demand", r.getDemand());
            row.put("nextAction", r.getNextAction());
            row.put("priority", r.getPriority());
            row.put("ownerUserId", r.getOwnerUserId());
            row.put("createTime", r.getCreateTime());
            RequirementDO requirement = requirementMapper.selectByReceptionId(r.getId());
            if (requirement != null) row.put("requirement", requirementMap(requirement));
            List<Map<String, Object>> transcripts = new ArrayList<>();
            for (ReceptionTranscriptDO t : transcriptMapper.selectListByReceptionId(r.getId())) {
                Map<String, Object> tm = new LinkedHashMap<>();
                tm.put("transcriptId", t.getId());
                tm.put("audioName", t.getAudioName());
                tm.put("provider", t.getProvider());
                tm.put("status", t.getStatus());
                tm.put("statusLabel", transcriptLabel(t.getStatus()));
                tm.put("transcript", t.getTranscript());
                tm.put("editedTranscript", t.getEditedTranscript());
                tm.put("summary", t.getSummary());
                tm.put("errorMsg", t.getErrorMsg());
                tm.put("createTime", t.getCreateTime());
                transcripts.add(tm);
            }
            row.put("transcripts", transcripts);
            receptions.add(row);
        }
        data.put("receptions", receptions);

        List<Map<String, Object>> requirements = new ArrayList<>();
        for (RequirementDO req : requirementMapper.selectList(new LambdaQueryWrapperX<RequirementDO>()
                .eq(RequirementDO::getCustomerId, c.getId())
                .orderByDesc(RequirementDO::getId).last("LIMIT " + MAX_RECEPTIONS))) {
            requirements.add(requirementMap(req));
        }
        data.put("requirements", requirements);

        List<Map<String, Object>> archives = new ArrayList<>();
        for (QaArchiveRespVO qa : qaArchiveService.listByCustomer(c.getId(), MAX_ARCHIVES)) {
            Map<String, Object> am = new LinkedHashMap<>();
            am.put("archiveId", qa.getId());
            am.put("projectId", qa.getProjectId());
            am.put("projectName", qa.getProjectName());
            am.put("receptionId", qa.getReceptionId());
            am.put("source", qa.getSource());
            am.put("sourceLabel", qa.getSourceLabel());
            am.put("question", qa.getQuestion());
            am.put("answer", qa.getAnswer());
            am.put("refs", qa.getRefs());
            am.put("createTime", qa.getCreateTime());
            archives.add(am);
        }
        data.put("qaArchives", archives);
        data.put("hint", "品牌资料/标准/政策口径请另调 kb.search；本上下文已含接待语音转写、需求确认单、关联项目与历史问答归档");
        return data;
    }

    @Override
    public String buildPromptText(Long customerId, Long projectId) {
        if (customerId == null) {
            if (projectId == null) return "";
            ProjectDO p = projectService.getProject(projectId);
            if (p == null || p.getCustomerId() == null) return "";
            customerId = p.getCustomerId();
        }
        Map<String, Object> ctx;
        try {
            ctx = buildContext(customerId);
        } catch (Exception e) {
            log.warn("[buildPromptText] 读取客户上下文失败 customerId={} err={}", customerId, e.getMessage());
            return "";
        }
        StringBuilder sb = new StringBuilder();
        @SuppressWarnings("unchecked")
        Map<String, Object> customer = (Map<String, Object>) ctx.get("customer");
        sb.append("\n【本次对话已绑定客户 #").append(customer.get("customerId")).append("】")
                .append(StrUtil.blankToDefault(asText(customer.get("name")), "-"))
                .append("；电话 ").append(StrUtil.blankToDefault(asText(customer.get("phoneMasked")), "未留"))
                .append("；项目名 ").append(StrUtil.blankToDefault(asText(customer.get("projectName")), "未填"))
                .append("；阶段 ").append(customer.get("stage") == null ? "未填" : customer.get("stage"))
                .append("\n");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> projects = (List<Map<String, Object>>) ctx.get("projects");
        if (projects != null && !projects.isEmpty()) {
            sb.append("【关联项目】");
            List<String> parts = new ArrayList<>();
            for (Map<String, Object> p : projects) {
                if (projectId != null && !Objects.equals(projectId, toLong(p.get("projectId")))) continue;
                parts.add("#" + p.get("projectId") + " " + StrUtil.blankToDefault(asText(p.get("name")), "-")
                        + (p.get("status") == null ? "" : "（状态 " + p.get("status") + "）"));
                if (parts.size() >= 5) break;
            }
            if (parts.isEmpty()) {
                for (Map<String, Object> p : projects) {
                    parts.add("#" + p.get("projectId") + " " + p.get("name"));
                    if (parts.size() >= 3) break;
                }
            }
            sb.append(String.join("；", parts)).append("\n");
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> receptions = (List<Map<String, Object>>) ctx.get("receptions");
        if (receptions != null && !receptions.isEmpty()) {
            sb.append("【最近接待与语音转写】\n");
            int shown = 0;
            for (Map<String, Object> r : receptions) {
                if (shown >= PROMPT_RECEPTIONS) break;
                sb.append("- ").append(r.get("receptionNo")).append(" ").append(r.get("statusLabel"))
                        .append(" ").append(StrUtil.blankToDefault(asText(r.get("source")), "到店"));
                if (r.get("projectName") != null) sb.append("，项目 ").append(r.get("projectName"));
                if (StrUtil.isNotBlank(asText(r.get("demand")))) {
                    sb.append("，需求：").append(StrUtil.maxLength(String.valueOf(r.get("demand")), 120));
                }
                sb.append("\n");
                Object req = r.get("requirement");
                if (req instanceof Map<?, ?> rm) {
                    sb.append("  需求确认单：").append(requirementBrief(rm)).append("\n");
                }
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> transcripts = (List<Map<String, Object>>) r.get("transcripts");
                if (transcripts != null) {
                    int ts = 0;
                    for (Map<String, Object> t : transcripts) {
                        String text = firstNonBlank(asText(t.get("editedTranscript")), asText(t.get("transcript")));
                        if (StrUtil.isBlank(text)) continue;
                        sb.append("  转写[").append(t.get("statusLabel")).append("]：")
                                .append(StrUtil.maxLength(text.replaceAll("\\s+", " "), PROMPT_TRANSCRIPT_CHARS)).append("\n");
                        if (++ts >= 2) break;
                    }
                }
                shown++;
            }
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> archives = (List<Map<String, Object>>) ctx.get("qaArchives");
        if (archives != null && !archives.isEmpty()) {
            sb.append("【历史问答归档（最近 ").append(Math.min(archives.size(), PROMPT_ARCHIVES)).append(" 条）】\n");
            int n = 0;
            for (Map<String, Object> a : archives) {
                if (n >= PROMPT_ARCHIVES) break;
                sb.append("- 问：").append(StrUtil.maxLength(asText(asText(a.get("question"))), 100))
                        .append(" → 答：").append(StrUtil.maxLength(asText(asText(a.get("answer"))), 160)).append("\n");
                n++;
            }
        }
        sb.append("回答客户相关问题时优先使用以上客户上下文；资料没有的不要编。\n");
        return sb.toString();
    }

    // ==================== 内部 ====================

    private List<Map<String, Object>> loadProjects(Long customerId) {
        ProjectPageReqVO reqVO = new ProjectPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(MAX_PROJECTS);
        reqVO.setCustomerId(customerId);
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            PageResult<ProjectDO> page = projectService.getProjectPage(reqVO);
            for (ProjectDO p : page.getList()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("projectId", p.getId());
                m.put("projectNo", p.getProjectNo());
                m.put("name", p.getName());
                m.put("status", p.getStatus());
                m.put("address", p.getAddress());
                m.put("managerId", p.getManagerId());
                m.put("startDate", p.getStartDate());
                m.put("planEndDate", p.getPlanEndDate());
                list.add(m);
            }
        } catch (Exception e) {
            log.warn("[loadProjects] 查询客户项目失败 customerId={} err={}", customerId, e.getMessage());
        }
        return list;
    }

    private String projectName(Long projectId) {
        if (projectId == null) return null;
        try {
            ProjectDO p = projectService.getProject(projectId);
            return p == null ? null : p.getName();
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, Object> requirementMap(RequirementDO req) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("requirementId", req.getId());
        m.put("receptionId", req.getReceptionId());
        m.put("customerId", req.getCustomerId());
        m.put("budgetMin", req.getBudgetMin());
        m.put("budgetMax", req.getBudgetMax());
        m.put("houseType", req.getHouseType());
        m.put("rooms", req.getRooms());
        m.put("areaSqm", req.getAreaSqm());
        m.put("stylePref", req.getStylePref());
        m.put("smartFocus", req.getSmartFocus());
        m.put("painPoints", req.getPainPoints());
        m.put("decisionMaker", req.getDecisionMaker());
        m.put("decisionRole", req.getDecisionRole());
        m.put("timeline", req.getTimeline());
        m.put("mustHave", req.getMustHave());
        m.put("excludeItems", req.getExcludeItems());
        m.put("confirmStatus", req.getConfirmStatus());
        m.put("confirmStatusLabel", req.getConfirmStatus() == null ? "未知"
                : req.getConfirmStatus() == 0 ? "草稿" : req.getConfirmStatus() == 1 ? "已确认" : "已作废");
        m.put("confirmedTime", req.getConfirmedTime());
        m.put("remark", req.getRemark());
        return m;
    }

    private static String requirementBrief(Map<?, ?> m) {
        List<String> parts = new ArrayList<>();
        appendPart(parts, "预算", range(m.get("budgetMin"), m.get("budgetMax")));
        appendPart(parts, "户型", asText(m.get("houseType")));
        appendPart(parts, "风格", asText(m.get("stylePref")));
        appendPart(parts, "智能重点", asText(m.get("smartFocus")));
        appendPart(parts, "必备", asText(m.get("mustHave")));
        appendPart(parts, "排除", asText(m.get("excludeItems")));
        appendPart(parts, "状态", asText(m.get("confirmStatusLabel")));
        return parts.isEmpty() ? "（空）" : String.join("；", parts);
    }

    private static void appendPart(List<String> parts, String label, String value) {
        if (StrUtil.isNotBlank(value)) {
            parts.add(label + "：" + StrUtil.maxLength(value, 80));
        }
    }

    private static String range(Object min, Object max) {
        String a = asText(min);
        String b = asText(max);
        if (StrUtil.isBlank(a) && StrUtil.isBlank(b)) return null;
        if (StrUtil.isBlank(a)) return "≤" + b;
        if (StrUtil.isBlank(b)) return "≥" + a;
        return a + "~" + b;
    }

    private static String firstNonBlank(String a, String b) {
        return StrUtil.isNotBlank(a) ? a : b;
    }

    private static String asText(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static Long toLong(Object o) {
        if (o instanceof Number n) return n.longValue();
        try {
            return o == null ? null : Long.parseLong(String.valueOf(o));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void assertDept(Long deptId) {
        try {
            DeptScopeUtils.assertSameDept(deptId);
        } catch (IllegalArgumentException ex) {
            throw invalidParamException(ex.getMessage());
        }
    }

    private static String mask(String phone) {
        return StrUtil.isBlank(phone) ? null : DesensitizedUtil.mobilePhone(phone);
    }

    private static String statusLabel(Integer s) {
        String[] labels = {"待跟进", "跟进中", "已转方案", "已成交", "已流失"};
        return s != null && s >= 0 && s < labels.length ? labels[s] : "未知";
    }

    private static String transcriptLabel(Integer s) {
        String[] labels = {"待校对", "已校对", "转写失败"};
        return s != null && s >= 0 && s < labels.length ? labels[s] : "未知";
    }
}