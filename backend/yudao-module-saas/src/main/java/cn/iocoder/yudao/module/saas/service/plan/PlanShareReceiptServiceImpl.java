/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptHandleReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptStatsRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptSubmitReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareReceiptSubmitRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareActivityDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareReceiptDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanShareMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanShareReceiptMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.*;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;

/**
 * 方案分享页客户回执 Service 实现
 *
 * <p>三条边界，改动前先读一遍：
 * <ol>
 *   <li><b>公开端只认 token</b>：token 查不到 / 已撤销 / 已过期，与取分享数据同一套话术，
 *       不暴露「token 存在但方案不存在」这类可用于探测的信息</li>
 *   <li><b>公开端响应不回流联系方式</b>：提交成功只返回回执编号、类型、时间与方案确认状态；
 *       称呼 / 电话 / IP 只在管理端列表里出现</li>
 *   <li><b>管理端所有读写信封在部门归属校验里</b>：按回执 / 方案关联的 plan.dept_id 收束，
 *       与分享列表、撤销同一套口径（{@link DeptScopeUtils#assertSameDept}）</li>
 * </ol>
 */
@Service
@Slf4j
public class PlanShareReceiptServiceImpl implements PlanShareReceiptService {

    /** 联系电话只做宽松格式校验：允许 + - 空格括号，长度 5–30；不强制大陆 11 位（可能有港澳台 / 座机） */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9+\\-() ]{5,30}$");

    private static final int MAX_IP_LENGTH = 64;

    @Resource
    private PlanShareReceiptMapper receiptMapper;
    @Resource
    private PlanShareMapper planShareMapper;
    @Resource
    private PlanMapper planMapper;
    @Resource
    private ShareAccessGuard accessGuard;
    @Resource
    private PlanShareActivityService planShareActivityService;

    // ==================== 公开端：提交回执 ====================

    @Override
    public PlanShareReceiptSubmitRespVO submitByToken(String token, PlanShareReceiptSubmitReqVO reqVO) {
        if (!StringUtils.hasText(token)) {
            throw exception(SHARE_TOKEN_EMPTY);
        }
        /*
         * 跨租户查 token：分享页没有登录态，没有 tenant-id 头。
         * 与 getPublicData / controlByToken 同一套流程：先忽略租户拿到分享记录，
         * 再用它自己的 tenantId 进入租户上下文做后续操作。
         */
        PlanShareDO share = TenantUtils.executeIgnore(
                () -> planShareMapper.selectByTokenIgnoreTenant(token.trim()));
        if (share == null) {
            throw exception(SHARE_NOT_EXISTS);
        }
        if (Integer.valueOf(PlanShareDO.STATUS_REVOKED).equals(share.getStatus())) {
            throw exception(SHARE_REVOKED);
        }
        if (share.getExpireTime() != null && share.getExpireTime().isBefore(LocalDateTime.now())) {
            throw exception(SHARE_EXPIRED);
        }

        // 1) 入参校验（话术给客户看，能说清楚怎么改）
        int type = reqVO.getReceiptType() == null ? 0 : reqVO.getReceiptType();
        if (type < PlanShareReceiptDO.TYPE_CONFIRM || type > PlanShareReceiptDO.TYPE_APPOINT) {
            throw exception(SHARE_RECEIPT_TYPE_INVALID);
        }
        String content = StrUtil.trimToNull(reqVO.getContent());
        if (content != null && content.length() > 500) {
            throw exception(SHARE_RECEIPT_CONTENT_TOO_LONG);
        }
        String contactName = StrUtil.trimToNull(reqVO.getContactName());
        if (contactName != null && contactName.length() > 60) {
            throw exception(SHARE_RECEIPT_CONTACT_INVALID);
        }
        String contactPhone = StrUtil.trimToNull(reqVO.getContactPhone());
        if (contactPhone != null && !PHONE_PATTERN.matcher(contactPhone).matches()) {
            throw exception(SHARE_RECEIPT_CONTACT_INVALID);
        }

        /*
         * 2) 限流：回执是「写」操作，独立分钟桶（rcpt:），不吃看方案 / 控设备的额度。
         *    放在 token 校验之后：无效 token 不消耗额度，避免随机 token 把真实客户的额度刷掉。
         */
        accessGuard.checkReceipt(ServletUtils.getClientIP());

        // 3) 落库（在分享所属租户上下文里插入，租户拦截器自动补 tenant_id）
        LocalDateTime now = LocalDateTime.now();
        PlanShareReceiptDO row = new PlanShareReceiptDO();
        row.setShareId(share.getId());
        row.setPlanId(share.getPlanId());
        row.setReceiptType(type);
        row.setContent(content);
        row.setContactName(contactName);
        row.setContactPhone(contactPhone);
        row.setStatus(PlanShareReceiptDO.STATUS_PENDING);
        row.setSubmitIp(truncateIp(ServletUtils.getClientIP()));
        row.setCreateTime(now);
        row.setUpdateTime(now);
        /*
         * 公开接口没有登录态：BaseDO 的 creator / updater 不会被自动填充，
         * 而 MyBatis-Plus 会把这两个字段按 NULL 显式写进 INSERT，触发 NOT NULL 约束。
         * 统一写 "0"（匿名客户），与「提交来源 IP」一起只用于内部审计。
         */
        row.setCreator("0");
        row.setUpdater("0");
        TenantUtils.execute(share.getTenantId(), () -> receiptMapper.insert(row));
        log.info("[share-receipt] 方案 {} 分享 {} 收到回执 type={}", share.getPlanId(), share.getId(), type);

        // 时间线：记录一次回执提交；详情只记回执类型名，不写留言正文与联系方式
        planShareActivityService.recordInternal(share.getId(), share.getPlanId(), share.getTenantId(),
                PlanShareActivityDO.TYPE_RECEIPT, null, null,
                "提交回执：" + PlanShareReceiptService.typeName(type));

        // 4) 确认状态：本次是确认，或历史上已确认过
        PlanShareReceiptDO latestConfirm = type == PlanShareReceiptDO.TYPE_CONFIRM
                ? row
                : TenantUtils.execute(share.getTenantId(), () -> latestConfirmOf(share.getId()));

        PlanShareReceiptSubmitRespVO resp = new PlanShareReceiptSubmitRespVO();
        resp.setId(row.getId());
        resp.setReceiptType(type);
        resp.setReceiptTypeName(PlanShareReceiptService.typeName(type));
        resp.setCreateTime(now);
        resp.setConfirmed(latestConfirm != null);
        resp.setConfirmTime(latestConfirm != null ? latestConfirm.getCreateTime() : null);
        return resp;
    }

    // ==================== 管理端：列表 / 处理 / 统计 ====================

    @Override
    public List<PlanShareReceiptRespVO> listByPlanId(Long planId) {
        List<PlanShareReceiptRespVO> result = new ArrayList<>();
        if (planId == null) {
            return result;
        }
        // 与 PlanShareServiceImpl#listByPlanId 同一套口径：方案不存在返回空；存在则校验部门归属
        PlanDO plan = planMapper.selectById(planId);
        if (plan == null) {
            return result;
        }
        try {
            DeptScopeUtils.assertSameDept(plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
        for (PlanShareReceiptDO row : receiptMapper.selectListByPlanId(planId)) {
            result.add(toRespVO(row));
        }
        return result;
    }

    @Override
    public List<PlanShareReceiptRespVO> listRecent(Long planId, Integer status, Integer receiptType, Integer limit) {
        List<Long> planIds = resolveScopePlanIds(planId, true);
        if (planIds.isEmpty()) {
            return List.of();
        }
        int size = limit == null || limit <= 0 ? 20 : Math.min(limit, 50);
        LambdaQueryWrapperX<PlanShareReceiptDO> wrapper = new LambdaQueryWrapperX<PlanShareReceiptDO>()
                .in(PlanShareReceiptDO::getPlanId, planIds)
                .eqIfPresent(PlanShareReceiptDO::getStatus, status)
                .eqIfPresent(PlanShareReceiptDO::getReceiptType, receiptType)
                .orderByDesc(PlanShareReceiptDO::getCreateTime)
                .orderByDesc(PlanShareReceiptDO::getId)
                .last("LIMIT " + size);
        List<PlanShareReceiptDO> rows = receiptMapper.selectList(wrapper);
        List<PlanShareReceiptRespVO> result = new ArrayList<>(rows.size());
        for (PlanShareReceiptDO row : rows) {
            result.add(toRespVO(row));
        }
        return result;
    }

    @Override
    public Boolean handle(PlanShareReceiptHandleReqVO reqVO) {
        PlanShareReceiptDO row = reqVO.getId() == null ? null : receiptMapper.selectById(reqVO.getId());
        if (row == null) {
            throw exception(SHARE_RECEIPT_NOT_EXISTS);
        }
        /*
         * 回执 id 是雪花号但列表里可见，不能只凭 id 就允许改状态：
         * 必须按所属方案的 dept_id 做部门归属校验，否则跨门店可以「处理」别家的客户回执。
         */
        PlanDO plan = row.getPlanId() == null ? null : planMapper.selectById(row.getPlanId());
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        try {
            DeptScopeUtils.assertSameDept(plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
        PlanShareReceiptDO update = new PlanShareReceiptDO();
        update.setId(row.getId());
        update.setStatus(PlanShareReceiptDO.STATUS_HANDLED);
        update.setHandleRemark(StrUtil.trimToNull(reqVO.getHandleRemark()));
        update.setHandleTime(LocalDateTime.now());
        update.setHandlerId(DeptScopeUtils.currentUserId());
        receiptMapper.updateById(update);
        log.info("[share-receipt] 回执 {} 已处理 plan={}", row.getId(), row.getPlanId());
        return true;
    }

    @Override
    public PlanShareReceiptStatsRespVO stats(Long planId) {
        LocalDateTime now = LocalDateTime.now();
        List<Long> planIds = resolveScopePlanIds(planId, true);

        PlanShareReceiptStatsRespVO vo = new PlanShareReceiptStatsRespVO();
        vo.setPlanId(planId);
        vo.setPlanTotal(planIds.size());
        vo.setSharedPlanTotal(0);
        vo.setConfirmedPlanTotal(0);
        vo.setConfirmRate(BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP));
        vo.setShareTotal(0);
        vo.setConfirmedShareTotal(0);
        vo.setViewTotal(0);
        vo.setReceiptTotal(0);
        vo.setPendingReceiptTotal(0);
        // 四种类型都给 0，前端图表不用再补空值
        Map<Integer, Integer> typeCounts = new LinkedHashMap<>();
        for (int t = PlanShareReceiptDO.TYPE_CONFIRM; t <= PlanShareReceiptDO.TYPE_APPOINT; t++) {
            typeCounts.put(t, 0);
        }
        if (planIds.isEmpty()) {
            vo.setByType(toTypeCounts(typeCounts));
            return vo;
        }

        // 1) 有效分享链接：未撤销 + 未过期
        List<PlanShareDO> shares = planShareMapper.selectList(new LambdaQueryWrapperX<PlanShareDO>()
                .in(PlanShareDO::getPlanId, planIds));
        Set<Long> validShareIds = new HashSet<>();
        Set<Long> sharedPlanIds = new HashSet<>();
        int viewTotal = 0;
        for (PlanShareDO s : shares) {
            boolean valid = !Integer.valueOf(PlanShareDO.STATUS_REVOKED).equals(s.getStatus())
                    && (s.getExpireTime() == null || !s.getExpireTime().isBefore(now));
            if (!valid) {
                continue;
            }
            validShareIds.add(s.getId());
            if (s.getPlanId() != null) {
                sharedPlanIds.add(s.getPlanId());
            }
            viewTotal += s.getViewCount() == null ? 0 : s.getViewCount();
        }
        vo.setShareTotal(validShareIds.size());
        vo.setSharedPlanTotal(sharedPlanIds.size());
        vo.setViewTotal(viewTotal);

        // 2) 回执：总数 / 待处理 / 分类计数取全部回执（撤销链接上的历史回执也要能被复盘看到）；
        //    确认类指标只认「有效分享链接」上的确认回执，避免撤销链接刷出的确认率
        List<PlanShareReceiptDO> receipts = receiptMapper.selectListByPlanIds(planIds);
        Set<Long> confirmedShareIds = new HashSet<>();
        Set<Long> confirmedPlanIds = new HashSet<>();
        int pending = 0;
        for (PlanShareReceiptDO r : receipts) {
            if (typeCounts.containsKey(r.getReceiptType())) {
                typeCounts.merge(r.getReceiptType(), 1, Integer::sum);
            }
            if (Integer.valueOf(PlanShareReceiptDO.STATUS_PENDING).equals(r.getStatus())) {
                pending++;
            }
            if (Integer.valueOf(PlanShareReceiptDO.TYPE_CONFIRM).equals(r.getReceiptType())
                    && validShareIds.contains(r.getShareId())) {
                confirmedShareIds.add(r.getShareId());
                if (r.getPlanId() != null) {
                    confirmedPlanIds.add(r.getPlanId());
                }
            }
        }
        vo.setReceiptTotal(receipts.size());
        vo.setPendingReceiptTotal(pending);
        vo.setConfirmedShareTotal(confirmedShareIds.size());
        vo.setConfirmedPlanTotal(confirmedPlanIds.size());
        int shared = sharedPlanIds.size();
        BigDecimal rate = shared == 0
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(confirmedPlanIds.size() * 100.0 / shared);
        vo.setConfirmRate(rate.setScale(1, RoundingMode.HALF_UP));
        vo.setByType(toTypeCounts(typeCounts));
        return vo;
    }

    // ==================== 摘要（分享列表 / 公开端复用） ====================

    @Override
    public ShareSummary summaryByShareId(Long shareId) {
        if (shareId == null) {
            return ShareSummary.EMPTY;
        }
        return summaryByShareIds(List.of(shareId)).getOrDefault(shareId, ShareSummary.EMPTY);
    }

    @Override
    public Map<Long, ShareSummary> summaryByShareIds(Collection<Long> shareIds) {
        Map<Long, ShareSummary> result = new HashMap<>();
        if (shareIds == null || shareIds.isEmpty()) {
            return result;
        }
        Map<Long, List<PlanShareReceiptDO>> grouped = new HashMap<>();
        for (PlanShareReceiptDO r : receiptMapper.selectListByShareIds(shareIds)) {
            if (r.getShareId() == null) {
                continue;
            }
            grouped.computeIfAbsent(r.getShareId(), k -> new ArrayList<>()).add(r);
        }
        for (Long shareId : shareIds) {
            if (shareId == null) {
                continue;
            }
            List<PlanShareReceiptDO> rows = grouped.get(shareId);
            if (rows == null || rows.isEmpty()) {
                result.put(shareId, ShareSummary.EMPTY);
                continue;
            }
            // rows 已按 create_time desc, id desc 排序：第一条即最近一条；确认回执的第一条即最近一次确认
            PlanShareReceiptDO latestConfirm = null;
            int pending = 0;
            for (PlanShareReceiptDO r : rows) {
                if (Integer.valueOf(PlanShareReceiptDO.STATUS_PENDING).equals(r.getStatus())) {
                    pending++;
                }
                if (latestConfirm == null && Integer.valueOf(PlanShareReceiptDO.TYPE_CONFIRM).equals(r.getReceiptType())) {
                    latestConfirm = r;
                }
            }
            result.put(shareId, new ShareSummary(rows.size(), pending, latestConfirm != null,
                    latestConfirm == null ? null : latestConfirm.getCreateTime(),
                    latestConfirm == null ? null : latestConfirm.getContactName(),
                    rows.get(0).getCreateTime()));
        }
        return result;
    }

    // ==================== 内部 ====================

    /**
     * 当前调用方数据范围内的方案编号列表
     *
     * @param planId     指定方案时只校验这一个方案的部门归属；为空时取数据范围内全部非模板方案
     * @param strictPlan 指定方案不存在时是否抛业务异常（管理端抛；工具场景可传 false 得到空列表）
     */
    private List<Long> resolveScopePlanIds(Long planId, boolean strictPlan) {
        if (planId != null) {
            PlanDO plan = planMapper.selectById(planId);
            if (plan == null) {
                if (strictPlan) {
                    throw exception(PLAN_NOT_EXISTS);
                }
                return List.of();
            }
            try {
                DeptScopeUtils.assertSameDept(plan.getDeptId());
            } catch (IllegalArgumentException e) {
                throw exception(PLAN_NO_PERMISSION);
            }
            return List.of(planId);
        }
        // 全店口径：只取当前账号数据范围内的方案（与方案列表 selectPage 的 dept 口径一致）
        LambdaQueryWrapperX<PlanDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.select(PlanDO::getId);
        wrapper.eq(PlanDO::getIsTemplate, Boolean.FALSE);
        DeptScopeUtils.applyDeptScope(wrapper, PlanDO::getDeptId, null);
        List<PlanDO> plans = planMapper.selectList(wrapper);
        List<Long> planIds = new ArrayList<>(plans.size());
        for (PlanDO p : plans) {
            planIds.add(p.getId());
        }
        return planIds;
    }

    /** 某条分享最近一次「确认方案」回执；没有确认过返回 null（必须在租户上下文里调用） */
    private PlanShareReceiptDO latestConfirmOf(Long shareId) {
        List<PlanShareReceiptDO> list = receiptMapper.selectList(new LambdaQueryWrapperX<PlanShareReceiptDO>()
                .eq(PlanShareReceiptDO::getShareId, shareId)
                .eq(PlanShareReceiptDO::getReceiptType, PlanShareReceiptDO.TYPE_CONFIRM)
                .orderByDesc(PlanShareReceiptDO::getCreateTime)
                .orderByDesc(PlanShareReceiptDO::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private PlanShareReceiptRespVO toRespVO(PlanShareReceiptDO row) {
        PlanShareReceiptRespVO vo = new PlanShareReceiptRespVO();
        vo.setId(row.getId());
        vo.setShareId(row.getShareId());
        vo.setPlanId(row.getPlanId());
        vo.setReceiptType(row.getReceiptType());
        vo.setReceiptTypeName(PlanShareReceiptService.typeName(row.getReceiptType()));
        vo.setContent(row.getContent());
        vo.setContactName(row.getContactName());
        vo.setContactPhone(row.getContactPhone());
        vo.setStatus(row.getStatus());
        vo.setHandleRemark(row.getHandleRemark());
        vo.setHandleTime(row.getHandleTime());
        vo.setHandlerId(row.getHandlerId());
        vo.setCreateTime(row.getCreateTime());
        return vo;
    }

    private List<PlanShareReceiptStatsRespVO.TypeCount> toTypeCounts(Map<Integer, Integer> typeCounts) {
        List<PlanShareReceiptStatsRespVO.TypeCount> list = new ArrayList<>(typeCounts.size());
        for (Map.Entry<Integer, Integer> e : typeCounts.entrySet()) {
            PlanShareReceiptStatsRespVO.TypeCount tc = new PlanShareReceiptStatsRespVO.TypeCount();
            tc.setReceiptType(e.getKey());
            tc.setTypeName(PlanShareReceiptService.typeName(e.getKey()));
            tc.setCount(e.getValue());
            list.add(tc);
        }
        return list;
    }

    private String truncateIp(String ip) {
        if (ip == null) {
            return null;
        }
        return ip.length() > MAX_IP_LENGTH ? ip.substring(0, MAX_IP_LENGTH) : ip;
    }
}