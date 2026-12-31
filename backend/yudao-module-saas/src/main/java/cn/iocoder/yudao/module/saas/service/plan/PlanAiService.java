/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanAiDraftRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanAiStatusRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanItemDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanRoomDO;
import cn.iocoder.yudao.module.saas.dal.mysql.customer.CustomerMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanItemMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanRoomMapper;
import cn.iocoder.yudao.module.saas.framework.aiservice.config.AiServiceProperties;
import cn.iocoder.yudao.module.saas.framework.aiservice.core.AiServiceClient;
import cn.iocoder.yudao.module.saas.framework.aiservice.core.AiServiceException;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.*;

/**
 * 方案页「AI 生成（调 A）」对接位（v1.2.0 B-1）。
 *
 * <p>职责边界：
 * <ul>
 *   <li>只调 A 侧公开 API（{@code orders/intake} → {@code orders/{id}/draft-plan}），
 *       不写回 A 数据库，不做双向同步；</li>
 *   <li>把 A 返回的不透明 planId、封面图链接与同步时间写回 B 的 {@code plan_main.ai_*} 扩展字段；</li>
 *   <li>未配置（{@code AISERVICE_BASE_URL} / {@code AISERVICE_API_KEY} 缺任一）时状态返回关闭，
 *       调用返回业务错误 {@link cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants#PLAN_AI_DISABLED}；</li>
 *   <li>同一方案再次调用复用已回填的 A 方案（幂等），不重复调用 A；</li>
 *   <li>部门数据范围沿用方案归属校验，跨门店返回 {@code PLAN_NO_PERMISSION}。</li>
 * </ul>
 */
@Service
@Validated
@Slf4j
public class PlanAiService {

    /** A 侧 intake 原文长度上限（A 的 schema：rawInput 10–4000） */
    private static final int RAW_INPUT_MAX = 4000;
    private static final int RAW_INPUT_MIN = 10;
    private static final String IDEMPOTENCY_PREFIX = "oss-plan-ai:";

    @Resource
    private PlanMapper planMapper;
    @Resource
    private PlanRoomMapper planRoomMapper;
    @Resource
    private PlanItemMapper planItemMapper;
    @Resource
    private CustomerMapper customerMapper;
    @Resource
    private AiServiceProperties aiServiceProperties;
    @Resource
    private AiServiceClient aiServiceClient;

    /** 对接位状态：默认关闭，配齐 A 侧地址与密钥才开启 */
    public PlanAiStatusRespVO getStatus() {
        PlanAiStatusRespVO vo = new PlanAiStatusRespVO();
        boolean enabled = aiServiceProperties != null && aiServiceProperties.isConfigured();
        vo.setEnabled(enabled);
        // 未开启时不回传 A 侧地址，避免暴露内部服务位置
        vo.setWebBaseUrl(enabled ? aiServiceProperties.normalizedWebBaseUrl() : null);
        return vo;
    }

    /**
     * 调用 A 侧为当前方案生成 AI 方案草稿，并把 A 方案 id / 封面图 / 同步时间回填到 B 的扩展字段。
     */
    public PlanAiDraftRespVO generateAiDraft(Long planId) {
        if (aiServiceProperties == null || !aiServiceProperties.isConfigured()) {
            throw exception(PLAN_AI_DISABLED);
        }
        PlanDO plan = planId == null ? null : planMapper.selectById(planId);
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        assertPlanDept(plan.getDeptId());
        if (Boolean.TRUE.equals(plan.getIsTemplate())) {
            throw exception(PLAN_AI_TEMPLATE_UNSUPPORTED);
        }

        // 已同步过：直接复用，不重复调 A（重复点击 / 刷新后再次点击都不会产生新方案）
        if (notBlank(plan.getAiExtPlanId())) {
            return buildResp(plan, true);
        }

        String rawInput = buildRawInput(plan);
        String clientRequestId = IDEMPOTENCY_PREFIX + plan.getId();
        try {
            String orderId = aiServiceClient.intake(rawInput, clientRequestId, "plan:" + plan.getId());
            AiServiceClient.DraftPlanResult result = aiServiceClient.draftPlan(orderId);
            if (!"ready".equals(result.status()) || !notBlank(result.planId())) {
                throw exception(PLAN_AI_DRAFT_NOT_READY, result.status());
            }
            String aiPlanId = result.planId();
            String coverUrl = aiServiceClient.fetchCoverUrl(aiPlanId);
            LocalDateTime now = LocalDateTime.now();
            planMapper.updateAiSync(plan.getId(), aiPlanId, coverUrl, now);
            plan.setAiExtPlanId(aiPlanId);
            plan.setAiCoverUrl(coverUrl);
            plan.setAiSyncedAt(now);
            log.info("[generateAiDraft][方案 {} 已对接 A 方案 {}，orderId={}，deduped={}]",
                    plan.getId(), aiPlanId, orderId, result.deduped());
            return buildResp(plan, false);
        } catch (AiServiceException e) {
            log.warn("[generateAiDraft][方案 {} 调用 A 失败：{}]", plan.getId(), e.getMessage());
            throw exception(PLAN_AI_CALL_FAILED, e.getMessage());
        }
    }

    /** 组装发给 A 的客户需求原文：只用本方案已有信息，不写手机号，截断到 A 的长度上限 */
    String buildRawInput(PlanDO plan) {
        StringBuilder sb = new StringBuilder();
        sb.append("【方案】").append(nullToEmpty(plan.getName()));
        if (notBlank(plan.getPlanNo())) {
            sb.append("（编号 ").append(plan.getPlanNo()).append("）");
        }
        CustomerDO customer = plan.getCustomerId() == null ? null : customerMapper.selectById(plan.getCustomerId());
        if (customer != null && notBlank(customer.getName())) {
            sb.append("\n【客户】").append(customer.getName());
        }
        if (notBlank(plan.getProjectName())) {
            sb.append("\n【项目】").append(plan.getProjectName());
        }
        if (notBlank(plan.getDescription())) {
            sb.append("\n【需求说明】").append(plan.getDescription());
        }
        List<PlanRoomDO> rooms = planRoomMapper.selectListByPlanId(plan.getId());
        if (rooms != null && !rooms.isEmpty()) {
            sb.append("\n【空间】").append(rooms.stream()
                    .map(PlanRoomDO::getName).filter(PlanAiService::notBlank)
                    .collect(Collectors.joining("、")));
        }
        List<PlanItemDO> items = planItemMapper.selectListByPlanId(plan.getId());
        if (items != null && !items.isEmpty()) {
            sb.append("\n【已选设备】共 ").append(items.size()).append(" 项");
        }
        String text = sb.toString().trim();
        if (text.length() > RAW_INPUT_MAX) {
            text = text.substring(0, RAW_INPUT_MAX);
        }
        if (text.length() < RAW_INPUT_MIN) {
            text = text + "\n（来自开放智能空间平台方案同步）";
        }
        return text;
    }

    private PlanAiDraftRespVO buildResp(PlanDO plan, boolean reused) {
        PlanAiDraftRespVO vo = new PlanAiDraftRespVO();
        vo.setPlanId(plan.getId());
        vo.setAiExtPlanId(plan.getAiExtPlanId());
        vo.setAiCoverUrl(plan.getAiCoverUrl());
        vo.setAiSyncedAt(plan.getAiSyncedAt());
        vo.setReused(reused);
        vo.setAiWebUrl(buildWebUrl(plan.getAiExtPlanId()));
        return vo;
    }

    /** A 侧方案页地址：{webBaseUrl}/plan?id=<extPlanId>&source=oss */
    String buildWebUrl(String aiExtPlanId) {
        String webBase = aiServiceProperties.normalizedWebBaseUrl();
        if (webBase == null || !notBlank(aiExtPlanId)) {
            return null;
        }
        return webBase + "/plan?id=" + URLEncoder.encode(aiExtPlanId, StandardCharsets.UTF_8).replace("+", "%20")
                + "&source=oss";
    }

    private void assertPlanDept(Long dataDeptId) {
        try {
            DeptScopeUtils.assertSameDept(dataDeptId);
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
