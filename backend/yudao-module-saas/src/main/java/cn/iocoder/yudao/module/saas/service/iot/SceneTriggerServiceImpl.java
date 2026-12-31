/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.service.TenantFrameworkService;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneTriggerCheckRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.SceneMapper;
import cn.iocoder.yudao.module.saas.service.iot.trigger.TriggerCondition;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.SCENE_TRIGGER_NO_INSTANCE;

/**
 * 场景自动触发 Service 实现
 *
 * ============ 五个必须知道的点 ============
 *
 * 1）定时任务没有登录人。
 *    DispatchServiceImpl 的下发流程会做实例授权校验（canControl(userId=null) 直接 false），
 *    所以自动触发走 {@link DispatchService#dispatchBySystem} —— 除授权外是同一条路径，
 *    审计记录格式完全一致。
 *
 * 2）每台实例只拉一次 states。
 *    按 instanceId 分好组再逐个实例拉全量，而不是「一个场景一次请求」：
 *    一个门店配 20 个自动场景，逐场景拉就是 20 次 /api/states（每次几百 KB）。
 *
 * 3）forSeconds 的计时器在内存里（{@link #firstMatchAt}）。
 *    **进程重启后计时归零**，也就是说「温度已持续 10 分钟超标」这件事重启后不再成立，
 *    需要重新累计。这是刻意的：把首次满足时间落库要多一列 + 每次判断一次写，
 *    而重启本身是低频事件，重新计时最多让一次触发晚 forSeconds 秒，业务上可接受。
 *    不要为了「精确」把这列加进库 —— 那会让 30 秒一轮的扫描每轮都写一次库。
 *
 * 4）冷却 = 数据库条件更新，而不是内存判断。
 *    claimTrigger 的 WHERE 里带 last_fire_time 条件，影响行数为 1 才下发，
 *    多实例部署时靠 PG 行锁天然互斥（不会两台机器各发一次命令）。
 *
 * 5）forSeconds 只影响「第一次成立前的等待」，触发后计时器不清零。
 *    条件一直成立时，重复触发的节奏由 cooldownSeconds 控制，而不是 forSeconds。
 */
@Service
@Validated
@Slf4j
public class SceneTriggerServiceImpl implements SceneTriggerService {

    /** 与 SceneServiceImpl 的口径一致：0 草稿 1 已发布 2 已停用 */
    private static final int STATUS_PUBLISHED = 1;

    /**
     * 「条件首次满足的时间」，key = sceneId:entityId
     *
     * 只在满足条件时才有条目，条件不成立会被立刻移除；
     * 场景被删除后会留一个不会再被读到的 LocalDateTime（几十字节），
     * 量级和「配了自动触发且当前满足条件」的场景数同阶，不值得为它加清理任务。
     */
    private final Map<String, LocalDateTime> firstMatchAt = new ConcurrentHashMap<>();

    @Resource
    private SceneMapper sceneMapper;
    @Resource
    private DeviceMapper deviceMapper;
    @Resource
    private SceneService sceneService;
    @Resource
    private DeviceService deviceService;
    @Resource
    private DispatchService dispatchService;
    @Resource
    private TenantFrameworkService tenantFrameworkService;

    // ==================== 定时扫描 ====================

    @Override
    public void scanAllTenants() {
        List<Long> tenantIds;
        try {
            tenantIds = tenantFrameworkService.getTenantIds();
        } catch (RuntimeException e) {
            // 租户表还没初始化 / 数据库抖动：本轮跳过，不要抛给调度器（会打满错误日志）
            log.error("[scanAllTenants] 读取租户列表失败，本轮跳过", e);
            return;
        }
        if (tenantIds == null || tenantIds.isEmpty()) {
            return;
        }
        for (Long tenantId : tenantIds) {
            try {
                // 每个租户单独设置上下文：不设的话租户拦截器拼不出 tenant_id，一条都查不到
                TenantUtils.execute(tenantId, this::scanCurrentTenant);
            } catch (RuntimeException e) {
                log.error("[scanAllTenants][租户({}) 扫描失败，继续下一个租户]", tenantId, e);
            }
        }
    }

    /** 当前租户内的一轮扫描 */
    private void scanCurrentTenant() {
        List<SceneDO> scenes = sceneMapper.selectListTriggerable();
        if (scenes.isEmpty()) {
            return;
        }

        // 先解析、分组：坏的触发条件在这一步就被丢掉，不进入后面的 HTTP 阶段
        Map<Long, List<TriggerTarget>> grouped = new LinkedHashMap<>();
        for (SceneDO scene : scenes) {
            TriggerCondition condition = TriggerCondition.parseQuietly(scene.getTrigger());
            if (condition == null) {
                log.warn("[scanCurrentTenant][场景({}) 的触发条件不合法，跳过] {}", scene.getId(), scene.getTrigger());
                continue;
            }
            Long instanceId = resolveInstanceId(condition);
            if (instanceId == null) {
                log.warn("[scanCurrentTenant][场景({}) 触发实体({}) 找不到所属实例，跳过]",
                        scene.getId(), condition.getEntityId());
                continue;
            }
            grouped.computeIfAbsent(instanceId, key -> new ArrayList<>()).add(new TriggerTarget(scene, condition, instanceId));
        }

        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<Long, List<TriggerTarget>> entry : grouped.entrySet()) {
            Long instanceId = entry.getKey();
            Map<String, String> states;
            try {
                states = deviceService.fetchStateSnapshot(instanceId);
            } catch (RuntimeException e) {
                // 单台实例不通不影响其它实例：HA 掉线时这一台的场景本轮全部跳过
                log.warn("[scanCurrentTenant][实例({}) 拉取状态失败，跳过 {} 个场景] {}",
                        instanceId, entry.getValue().size(), e.getMessage());
                continue;
            }
            for (TriggerTarget target : entry.getValue()) {
                try {
                    evaluate(target, states.get(target.condition().getEntityId()), now, true, true);
                } catch (RuntimeException e) {
                    log.error("[scanCurrentTenant][场景({}) 触发判断/下发异常]", target.scene().getId(), e);
                }
            }
        }
    }

    // ==================== 手动自检 ====================

    @Override
    public SceneTriggerCheckRespVO check(Long sceneId, boolean fire) {
        SceneDO scene = sceneService.getScene(sceneId);
        TriggerCondition condition = TriggerCondition.parseStrict(scene.getTrigger());
        Long instanceId = resolveInstanceId(condition);
        if (instanceId == null) {
            throw exception(SCENE_TRIGGER_NO_INSTANCE, condition.getEntityId());
        }
        if (!Integer.valueOf(STATUS_PUBLISHED).equals(scene.getStatus())) {
            SceneTriggerCheckRespVO resp = base(scene, condition, instanceId);
            resp.setCheckTime(LocalDateTime.now());
            resp.setReady(false);
            resp.setReason("场景当前不是已发布状态（draft/disabled），自动触发不会生效");
            return resp;
        }
        Map<String, String> states;
        try {
            states = deviceService.fetchStateSnapshot(instanceId);
        } catch (RuntimeException e) {
            SceneTriggerCheckRespVO resp = base(scene, condition, instanceId);
            resp.setCheckTime(LocalDateTime.now());
            resp.setReady(false);
            resp.setReason("读取 HA 状态失败：" + e.getMessage());
            return resp;
        }
        return evaluate(new TriggerTarget(scene, condition, instanceId),
                states.get(condition.getEntityId()), LocalDateTime.now(), fire, false);
    }

    // ==================== 单场景判断 ====================

    /**
     * 判断一个场景并（可选）下发
     *
     * @param rawState 本次读到的 HA 原始状态；null 表示 HA 没有返回这个实体
     * @param fire     是否允许下发
     * @param system   true = 定时任务触发（跳过授权校验），false = 人点的手动自检
     */
    private SceneTriggerCheckRespVO evaluate(TriggerTarget target, String rawState,
                                             LocalDateTime now, boolean fire, boolean system) {
        SceneDO scene = target.scene();
        TriggerCondition condition = target.condition();
        String key = key(scene, condition);

        SceneTriggerCheckRespVO resp = base(scene, condition, target.instanceId());
        resp.setCheckTime(now);
        resp.setCurrentValue(rawState);
        resp.setForSeconds(condition.effectiveForSeconds());
        resp.setCooldownRemainSeconds(cooldownRemainSeconds(scene, condition, now));

        if (!StringUtils.hasText(rawState)) {
            firstMatchAt.remove(key);
            resp.setMatched(false);
            resp.setReady(false);
            resp.setReason("HA 没有返回这个实体的状态（可能还没同步设备，或实体已从 HA 删除）");
            return resp;
        }
        BigDecimal current = TriggerCondition.decimalOf(rawState);
        if (current == null) {
            firstMatchAt.remove(key);
            resp.setMatched(false);
            resp.setReady(false);
            resp.setReason("当前值「" + rawState + "」不是数值，无法与阈值比较");
            return resp;
        }
        if (!condition.test(current)) {
            // 抖动回落即清零：forSeconds 要的是「连续满足」，断一次就重新计时
            firstMatchAt.remove(key);
            resp.setMatched(false);
            resp.setReady(false);
            resp.setHeldSeconds(0L);
            resp.setReason("当前值 " + current.toPlainString() + " 未满足条件 " + condition.describe());
            return resp;
        }

        resp.setMatched(true);
        LocalDateTime first = firstMatchAt.computeIfAbsent(key, k -> now);
        long heldSeconds = Math.max(0L, Duration.between(first, now).getSeconds());
        resp.setHeldSeconds(heldSeconds);
        int required = condition.effectiveForSeconds();
        if (heldSeconds < required) {
            resp.setReady(false);
            resp.setReason("条件已成立 " + heldSeconds + " 秒，还需持续 " + (required - heldSeconds)
                    + " 秒才触发（forSeconds=" + required + "）");
            return resp;
        }

        resp.setReady(true);
        if (!fire) {
            resp.setFired(false);
            resp.setReason("条件成立（本次只做判断，没有下发）");
            return resp;
        }

        // 冷却 + 多实例互斥：抢到才下发
        int cooldown = condition.effectiveCooldownSeconds(scene.getCooldownSeconds());
        int claimed = sceneMapper.claimTrigger(scene.getId(), now, now.minusSeconds(cooldown));
        if (claimed == 0) {
            resp.setFired(false);
            resp.setCooldownRemainSeconds(cooldownRemainSeconds(scene, condition, now));
            resp.setReason("条件成立，但还在冷却中或已被其它节点抢占（cooldownSeconds=" + cooldown + "），本次不重复触发");
            return resp;
        }

        DispatchReqVO dispatchReq = new DispatchReqVO();
        dispatchReq.setSceneId(scene.getId());
        dispatchReq.setInstanceId(target.instanceId());
        try {
            Long dispatchId = system
                    ? dispatchService.dispatchBySystem(dispatchReq)
                    : dispatchService.dispatch(dispatchReq);
            resp.setFired(true);
            resp.setDispatchId(dispatchId);
            resp.setCooldownRemainSeconds(cooldown);
            resp.setReason("条件成立并已下发，下发记录 #" + dispatchId);
        } catch (RuntimeException e) {
            // 已经抢占过冷却：这一轮不会重试，避免 HA 掉线时每 30 秒重发一次
            resp.setFired(false);
            resp.setReason("条件成立，但下发失败：" + e.getMessage());
            log.warn("[evaluate][场景({}) 自动下发失败，冷却已消耗]", scene.getId(), e);
        }
        return resp;
    }

    // ==================== 工具 ====================

    private SceneTriggerCheckRespVO base(SceneDO scene, TriggerCondition condition, Long instanceId) {
        SceneTriggerCheckRespVO resp = new SceneTriggerCheckRespVO();
        resp.setSceneId(scene.getId());
        resp.setSceneName(scene.getName());
        resp.setTriggerType(condition.getType());
        resp.setEntityId(condition.getEntityId());
        resp.setCondition(condition.describe());
        resp.setInstanceId(instanceId);
        resp.setMatched(false);
        resp.setReady(false);
        resp.setFired(false);
        resp.setHeldSeconds(0L);
        resp.setCooldownRemainSeconds(0);
        return resp;
    }

    /**
     * 触发条件里的实例：填了就用，没填按实体反查设备表
     *
     * 反查取 id 最小的那条（同一实体在演示环境可能同时存在于多套 HA），
     * 要精确控制时在触发条件里写 instanceId。
     */
    private Long resolveInstanceId(TriggerCondition condition) {
        if (condition.getInstanceId() != null) {
            return condition.getInstanceId();
        }
        List<DeviceDO> devices = deviceMapper.selectList(new LambdaQueryWrapperX<DeviceDO>()
                .eq(DeviceDO::getEntityId, condition.getEntityId())
                .orderByAsc(DeviceDO::getId)
                .last("LIMIT 1"));
        return devices.isEmpty() ? null : devices.get(0).getInstanceId();
    }

    private int cooldownRemainSeconds(SceneDO scene, TriggerCondition condition, LocalDateTime now) {
        if (scene.getLastFireTime() == null) {
            return 0;
        }
        int cooldown = condition.effectiveCooldownSeconds(scene.getCooldownSeconds());
        if (cooldown <= 0) {
            return 0;
        }
        long passed = Duration.between(scene.getLastFireTime(), now).getSeconds();
        return (int) Math.max(0L, cooldown - passed);
    }

    private String key(SceneDO scene, TriggerCondition condition) {
        return scene.getId() + ":" + condition.getEntityId();
    }

    /** 一个场景 + 解析好的触发条件 + 它落在哪台实例 */
    private record TriggerTarget(SceneDO scene, TriggerCondition condition, Long instanceId) {
    }

}
