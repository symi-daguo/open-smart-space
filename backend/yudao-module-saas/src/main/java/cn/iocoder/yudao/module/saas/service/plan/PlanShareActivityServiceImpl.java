/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareActivityReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareActivityRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareActivityDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanShareActivityMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanShareMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.SHARE_ACTIVITY_TYPE_INVALID;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.SHARE_EXPIRED;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.SHARE_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.SHARE_REVOKED;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.SHARE_TOKEN_EMPTY;

/**
 * 分享活动时间线 Service 实现。
 *
 * <p>两条边界：
 * <ol>
 *   <li>公开端只认 token，不接受 planId；无效 / 撤销 / 过期与分享取数同一套话术，不探测差异</li>
 *   <li>管理端列表按方案 dept_id 做部门归属校验，且不回传 IP / UA</li>
 * </ol>
 */
@Service
@Slf4j
public class PlanShareActivityServiceImpl implements PlanShareActivityService {

    /** 公开端主动上报只允许翻页 / 停留；打开、回执、设备操作由内部链路记录 */
    private static final Set<String> PUBLIC_ALLOWED_TYPES = Set.of(
            PlanShareActivityDO.TYPE_PAGE, PlanShareActivityDO.TYPE_DWELL);

    private static final int MAX_DETAIL_LENGTH = 200;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 200;

    @Resource
    private PlanShareMapper planShareMapper;
    @Resource
    private PlanMapper planMapper;
    @Resource
    private PlanShareActivityMapper activityMapper;
    @Resource
    private ShareAccessGuard accessGuard;

    @Override
    public void recordPublicActivity(String token, PlanShareActivityReqVO reqVO) {
        if (!StringUtils.hasText(token)) {
            throw exception(SHARE_TOKEN_EMPTY);
        }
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

        String activityType = reqVO.getType() == null ? null : reqVO.getType().trim();
        if (activityType == null || !PUBLIC_ALLOWED_TYPES.contains(activityType)) {
            throw exception(SHARE_ACTIVITY_TYPE_INVALID);
        }

        // 活动上报是写操作：独立分钟桶（act:），不吃看方案 / 控设备 / 回执的额度
        accessGuard.checkActivity(ServletUtils.getClientIP());

        recordInternal(share.getId(), share.getPlanId(), share.getTenantId(), activityType,
                reqVO.getPageNo(), reqVO.getDwellMs(), reqVO.getDetail());
    }

    @Override
    public List<PlanShareActivityRespVO> list(Long planId, Long shareId, Integer limit) {
        List<PlanShareActivityRespVO> result = new ArrayList<>();
        if (planId == null && shareId == null) {
            return result;
        }
        // 传 shareId：先反查分享记录归属的方案，再走同一套部门归属校验
        if (planId == null) {
            PlanShareDO share = planShareMapper.selectById(shareId);
            if (share == null) {
                return result;
            }
            planId = share.getPlanId();
        }
        PlanDO plan = planMapper.selectById(planId);
        if (plan == null) {
            return result;
        }
        try {
            DeptScopeUtils.assertSameDept(plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
        int size = clampLimit(limit);
        List<PlanShareActivityDO> rows = shareId != null
                ? activityMapper.selectListByShareId(shareId, size)
                : activityMapper.selectListByPlanId(planId, size);
        for (PlanShareActivityDO row : rows) {
            result.add(toRespVO(row));
        }
        return result;
    }

    @Override
    public void recordInternal(Long shareId, Long planId, Long tenantId, String activityType,
                               Integer pageNo, Integer dwellMs, String detail) {
        if (shareId == null || planId == null || activityType == null) {
            return;
        }
        PlanShareActivityDO row = new PlanShareActivityDO();
        row.setShareId(shareId);
        row.setPlanId(planId);
        row.setActivityType(activityType);
        row.setPageNo(pageNo);
        row.setDwellMs(dwellMs);
        row.setDetail(truncateDetail(detail));
        row.setClientIp(truncateIp(ServletUtils.getClientIP()));
        row.setUserAgent(truncateUserAgent(ServletUtils.getUserAgent()));
        row.setCreator("0");
        row.setUpdater("0");
        row.setCreateTime(LocalDateTime.now());
        try {
            TenantUtils.execute(tenantId, () -> activityMapper.insert(row));
        } catch (RuntimeException e) {
            // 活动时间线是辅助轨迹：写失败不阻断主流程（打开 / 回执 / 控制），只记日志
            log.warn("[recordInternal][活动时间线写入失败] shareId={} planId={} type={}", shareId, planId, activityType, e);
        }
    }

    private static int clampLimit(Integer limit) {
        if (limit == null) {
            return MAX_LIMIT;
        }
        return Math.min(MAX_LIMIT, Math.max(MIN_LIMIT, limit));
    }

    private PlanShareActivityRespVO toRespVO(PlanShareActivityDO row) {
        PlanShareActivityRespVO vo = new PlanShareActivityRespVO();
        vo.setId(row.getId());
        vo.setShareId(row.getShareId());
        vo.setPlanId(row.getPlanId());
        vo.setType(row.getActivityType());
        vo.setTypeName(typeName(row.getActivityType()));
        vo.setPageNo(row.getPageNo());
        vo.setDwellMs(row.getDwellMs());
        vo.setDetail(row.getDetail());
        vo.setCreateTime(row.getCreateTime());
        return vo;
    }

    private static String typeName(String activityType) {
        if (activityType == null) {
            return "";
        }
        return switch (activityType) {
            case PlanShareActivityDO.TYPE_OPEN -> "打开";
            case PlanShareActivityDO.TYPE_PAGE -> "翻页";
            case PlanShareActivityDO.TYPE_DWELL -> "停留";
            case PlanShareActivityDO.TYPE_RECEIPT -> "回执";
            case PlanShareActivityDO.TYPE_CONTROL -> "设备操作";
            default -> activityType;
        };
    }

    private static String truncateDetail(String detail) {
        if (detail == null) {
            return null;
        }
        String trimmed = detail.trim();
        return trimmed.length() <= MAX_DETAIL_LENGTH ? trimmed : trimmed.substring(0, MAX_DETAIL_LENGTH);
    }

    private static String truncateIp(String ip) {
        if (ip == null) {
            return null;
        }
        return ip.length() > 64 ? ip.substring(0, 64) : ip;
    }

    private static String truncateUserAgent(String ua) {
        if (ua == null) {
            return null;
        }
        return ua.length() > 255 ? ua.substring(0, 255) : ua;
    }
}
