/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanSharePublicRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareActivityDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareDO;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.plan.PlanShareMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.PlanDesignerErrorCode.*;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PLAN_NO_PERMISSION;

/**
 * 方案客户分享 Service 实现
 *
 * <p>安全上的三条线，改动前先读一遍：
 * <ol>
 *   <li><b>token 不可猜</b>：32 位 SecureRandom base62（约 190 bit），不是 id 变形</li>
 *   <li><b>数据要裁剪</b>：见 {@link PlanShareDataBuilder}，价格一律不给</li>
 *   <li><b>撤销立即生效</b>：查 token 时同步判断 status，不缓存分享数据</li>
 * </ol>
 */
@Service
@Slf4j
public class PlanShareServiceImpl implements PlanShareService {

    /** base62：去掉容易看混的 0/O/1/l/I，减少人工抄链接抄错 */
    private static final char[] ALPHABET =
            "23456789abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    private static final int TOKEN_LENGTH = 32;

    private final SecureRandom random = new SecureRandom();

    @Resource
    private PlanShareMapper planShareMapper;
    @Resource
    private PlanMapper planSharePlanMapper;
    @Resource
    private PlanShareDataBuilder planShareDataBuilder;

    @Resource
    private ShareAccessGuard accessGuard;
    /** 1.0.10 分享页回执：列表 / 公开端需要补「是否已确认」与回执摘要 */
    @Resource
    private PlanShareReceiptService planShareReceiptService;

    /** 1.0.12 分享活动时间线：打开 / 设备操作轨迹落库，供管理端回看 */
    @Resource
    private PlanShareActivityService planShareActivityService;

    /**
     * 分享页的设备控制复用它 —— 和设计器的控制走同一套下发逻辑。
     *
     * <p>用 {@code @Lazy} 断开循环：PlanDesignerServiceImpl 依赖 PlanShareDataBuilder，
     * 而 PlanShareDataBuilder 又反过来查分享数据。启动时不去解决这个环，用到再取。
     */
    @Resource
    @org.springframework.context.annotation.Lazy
    private PlanDesignerService planDesignerService;

    // ==================== 管理端：发链接 ====================

    @Override
    public PlanShareRespVO create(PlanShareCreateReqVO reqVO) {
        PlanDO plan = reqVO.getPlanId() == null ? null : planSharePlanMapper.selectById(reqVO.getPlanId());
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        try {
            DeptScopeUtils.assertSameDept(plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }

        int mode = reqVO.getMode() == null ? PlanShareDO.MODE_DEMO : reqVO.getMode();
        /*
         * 演示模式强制关掉真机控制。
         *
         * 不靠前端「别勾」来保证 —— 客户拿到的是一条链接，链接里带什么就是什么。
         * 只要 allowDevice 是 true，哪怕业务员本意是给客户随便看看，
         * 客户点两下就真把业主家的灯开关了。
         */
        boolean allowDevice = mode == PlanShareDO.MODE_ACCEPT && Boolean.TRUE.equals(reqVO.getAllowDevice());

        PlanShareDO share = new PlanShareDO();
        share.setPlanId(plan.getId());
        share.setToken(randomToken());
        share.setMode(mode);
        share.setAllowDevice(allowDevice);
        // 报价默认给客户看（reqVO 里默认 true）；显式传 false 才剥价
        share.setAllowPrice(!Boolean.FALSE.equals(reqVO.getAllowPrice()));
        share.setExpireTime(resolveExpireTime(reqVO.getExpireDays()));
        share.setViewCount(0);
        share.setStatus(PlanShareDO.STATUS_VALID);
        share.setRemark(reqVO.getRemark());
        planShareMapper.insert(share);
        log.info("[share] 方案 {} 生成分享链接 mode={} allowDevice={}", plan.getId(), mode, allowDevice);
        // 刚生成的链接必然没有回执
        return toRespVO(share, PlanShareReceiptService.ShareSummary.EMPTY);
    }

    @Override
    public List<PlanShareRespVO> listByPlanId(Long planId) {
        List<PlanShareRespVO> result = new ArrayList<>();
        if (planId == null) {
            return result;
        }
        /*
         * 必须校验方案归属。
         *
         * planId 是自增整数，不校验的话示例门店甲业务员传 1042 就能拿到示例门店乙方案的 token，
         * 再打开 /share/plan/{token} 看到别家客户的姓名、小区、户型、报价 ——
         * token 本身再随机也拦不住「从列表接口把 token 读出来」这条路。
         */
        PlanDO plan = planSharePlanMapper.selectById(planId);
        if (plan == null) {
            return result;
        }
        try {
            DeptScopeUtils.assertSameDept(plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
        List<PlanShareDO> shares = planShareMapper.selectListByPlanId(planId);
        // 1.0.10：每条链接带上客户回执摘要（已确认 / 回执数 / 待处理数），一次批量查询，不 N+1
        List<Long> shareIds = new ArrayList<>(shares.size());
        for (PlanShareDO share : shares) {
            shareIds.add(share.getId());
        }
        Map<Long, PlanShareReceiptService.ShareSummary> summaries = shareIds.isEmpty()
                ? new HashMap<>() : planShareReceiptService.summaryByShareIds(shareIds);
        for (PlanShareDO share : shares) {
            result.add(toRespVO(share, summaries.getOrDefault(share.getId(), PlanShareReceiptService.ShareSummary.EMPTY)));
        }
        return result;
    }

    @Override
    public void revoke(Long id) {
        PlanShareDO share = id == null ? null : planShareMapper.selectById(id);
        if (share == null) {
            throw exception(SHARE_NOT_EXISTS);
        }
        /*
         * 撤销同样要校验归属：share.id 也是自增整数。
         * 不校验的话 DELETE /admin-api/saas/plan/share/revoke?id=8891
         * 就能让示例门店乙发给业主的链接立刻失效，业主点开只看到「链接已撤销」。
         */
        PlanDO plan = share.getPlanId() == null ? null : planSharePlanMapper.selectById(share.getPlanId());
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        try {
            DeptScopeUtils.assertSameDept(plan.getDeptId());
        } catch (IllegalArgumentException e) {
            throw exception(PLAN_NO_PERMISSION);
        }
        if (PlanShareDO.STATUS_REVOKED == (share.getStatus() == null
                ? PlanShareDO.STATUS_VALID : share.getStatus())) {
            throw exception(SHARE_ALREADY_REVOKED);
        }
        PlanShareDO update = new PlanShareDO();
        update.setId(id);
        update.setStatus(PlanShareDO.STATUS_REVOKED);
        planShareMapper.updateById(update);
        log.info("[share] 分享 {} 已撤销", id);
    }

    // ==================== 公开端：拿数据 ====================

    @Override
    public PlanSharePublicRespVO getPublicData(String token) {
        if (!StringUtils.hasText(token)) {
            throw exception(SHARE_TOKEN_EMPTY);
        }
        /*
         * 跨租户查询：分享页没有登录态，也就没有 tenant-id 头。
         * 不忽略租户的话，租户拦截器会补一个查不到任何数据的条件。
         *
         * 拿到记录后立刻用**它自己的** tenantId 进入租户上下文做后续查询 ——
         * 这样方案、房间、点位、场景全部限定在原租户内，
         * token 只是「允许看这一份」，不是「允许看这个租户」。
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

        /*
         * 限流放在「token 有效 + 未撤销 + 未过期」之后：
         * 无效 token 不该消耗额度（否则有人拿随机 token 刷，会把真实客户的额度刷掉），
         * 但也不该让它无限试 —— 那层由网关/防火墙管，这里管的是「有效链接被反复刷」。
         */
        accessGuard.check(token.trim(), ServletUtils.getClientIP());

        // 时间线：记录一次打开；写入失败不阻断展示（见 recordInternal 内部兜底）
        planShareActivityService.recordInternal(share.getId(), share.getPlanId(), share.getTenantId(),
                PlanShareActivityDO.TYPE_OPEN, null, null, "打开分享页");

        PlanSharePublicRespVO vo = TenantUtils.execute(share.getTenantId(), () -> {
            PlanSharePublicRespVO data = planShareDataBuilder.build(share);
            // 1.0.10：客户打开分享页时回传「是否已确认」——已确认的页面直接展示确认态，而不是又让客户点一次
            PlanShareReceiptService.ShareSummary summary = planShareReceiptService.summaryByShareId(share.getId());
            data.setConfirmed(summary.confirmed());
            data.setConfirmTime(summary.confirmTime());
            return data;
        });
        /*
         * 计数必须在租户上下文里执行。
         *
         * TenantDatabaseInterceptor 取租户用的是 getRequiredTenantId() —— 没有租户上下文
         * 不是「不加条件」而是**直接抛异常**。上面 build 的 execute 返回后上下文已经还原，
         * 所以原来这行每次访问都抛一次、被 catch 吞成一条 warn：
         * view_count 恒为 0、last_view_time 恒空，销售看不到「这条链接被看了几次」。
         * 失败仍然不影响看方案，但异常不再来自「忘了带租户」。
         */
        try {
            TenantUtils.execute(share.getTenantId(), () -> planShareMapper.increaseViewCount(share.getId()));
        } catch (RuntimeException e) {
            log.warn("[share] 访问计数写入失败（不影响展示）：{}", e.getMessage());
        }
        return vo;
    }

    @Override
    public cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlRespVO controlByToken(
            String token,
            cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanItemControlReqVO reqVO) {
        if (token == null || token.isBlank()) {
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
        /*
         * 设备操作要单独授权。
         *
         * 「能看方案」不等于「能控设备」：有些门店只想给客户看效果，
         * 不想让客户在自己家里乱点（真机在客户家里，误触是实际损失）。
         * 所以这条链路必须显式检查 allowDevice，不能因为分享有效就放行。
         */
        if (Boolean.FALSE.equals(share.getAllowDevice())) {
            throw exception(SHARE_DEVICE_DISABLED);
        }
        /*
         * 演示模式只让画面动。
         *
         * 「能点」和「能动真机」是两件事：
         *   演示链接（mode=1）发给客户自己看，客户按一下灯要在画面上亮起来，
         *     但绝不能碰到业主家真实设备 —— 误触是实际损失。
         *   验收链接（mode=2）是现场核对，才真的下发。
         */
        boolean demoOnly = !Integer.valueOf(PlanShareDO.MODE_ACCEPT).equals(share.getMode());
        /*
         * 设备控制必须单独限流。
         *
         * getPublicData 的 30 次/分钟拦不到这条路：验收链接被转发后，
         * 一个 20 行脚本就能把真机继电器反复通断几千次（真机在客户家里）。
         * 独立 key 前缀（ctl:）避免和「看方案」互相吃额度。
         */
        accessGuard.checkControl(ServletUtils.getClientIP());
        // 时间线：记录一次设备操作；详情只记服务动作并截断 60 字符，不记点位编号与下发参数全文
        String service = reqVO.getService();
        String controlDetail = service == null ? "" : service.length() > 60 ? service.substring(0, 60) : service;
        planShareActivityService.recordInternal(share.getId(), share.getPlanId(), share.getTenantId(),
                PlanShareActivityDO.TYPE_CONTROL, null, null, controlDetail);
        return TenantUtils.execute(share.getTenantId(),
                () -> planDesignerService.controlItemForShare(share.getPlanId(), reqVO, demoOnly));
    }

    // ==================== 内部 ====================

    private LocalDateTime resolveExpireTime(Integer expireDays) {
        if (expireDays == null || expireDays <= 0) {
            return null;
        }
        return LocalDateTime.now().plusDays(expireDays);
    }

    private String randomToken() {
        StringBuilder sb = new StringBuilder(TOKEN_LENGTH);
        for (int i = 0; i < TOKEN_LENGTH; i++) {
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }

    private PlanShareRespVO toRespVO(PlanShareDO share, PlanShareReceiptService.ShareSummary summary) {
        PlanShareReceiptService.ShareSummary s = summary == null ? PlanShareReceiptService.ShareSummary.EMPTY : summary;
        PlanShareRespVO vo = new PlanShareRespVO();
        vo.setId(share.getId());
        vo.setPlanId(share.getPlanId());
        vo.setToken(share.getToken());
        vo.setMode(share.getMode());
        vo.setAllowDevice(share.getAllowDevice());
        vo.setExpireTime(share.getExpireTime());
        vo.setViewCount(share.getViewCount());
        vo.setLastViewTime(share.getLastViewTime());
        vo.setConfirmed(s.confirmed());
        vo.setConfirmTime(s.confirmTime());
        vo.setConfirmName(s.confirmName());
        vo.setReceiptCount(s.receiptCount());
        vo.setPendingReceiptCount(s.pendingCount());
        vo.setLastReceiptTime(s.lastReceiptTime());
        vo.setStatus(share.getStatus());
        vo.setRemark(share.getRemark());
        vo.setCreateTime(share.getCreateTime());
        return vo;
    }
}
