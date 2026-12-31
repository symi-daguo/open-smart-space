/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertEventDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.AlertRuleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.AlertEventMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.AlertRuleMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.HaInstanceMapper;
import cn.iocoder.yudao.module.saas.service.linkage.LinkageService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 告警检测引擎（AlertServiceImpl 的「跑一轮」部分）
 *
 * 单独抽出来是为了让 CRUD 和检测互不干扰：检测这块有 3 种规则 × 2 种取数方式
 * （探活 / 拉 states）+ 去重 + 通知，和增删改查放在同一个类里会迅速膨胀到没法读。
 *
 * ============ 四个关键决策 ============
 *
 * 1）「实例离线」用探活，不用 iot_ha_instance.status。
 *    那一列只在手动 testConnection / syncDevices 时更新，可能是几天前的值；
 *    拿它做告警会出现「HA 早就挂了，告警永远不响」。这里用 HaClient.ping（5 秒硬超时）。
 *
 * 2）「设备离线 / 数值阈值」必须回源拉 states。
 *    iot_device.state / available 是最后一次同步的快照，HA 侧变化不会推给我们，
 *    拿快照判断等于永远不告警。所以按实例拉一次全量（每台实例每轮只拉一次，
 *    缓存在本轮方法的局部 map 里），拉取失败的实例本轮直接跳过 ——
 *    不能因为 HA 不通就把它下面几百台设备全报成离线，那才是真正的告警风暴。
 *
 * 3）去重窗口 10 分钟。
 *    温度超标会持续几小时，不去重就是每 60 秒一条事件、每 60 秒一条群机器人消息。
 *
 * 4）通知失败不影响事件落库。
 *    先通知、再插入（一次 INSERT 定稿）。没配 webhook 时 notify_status=2，事件照落。
 *
 * 5）持续态只告警一次（进程内活跃集合）。
 *    光靠 10 分钟窗口仍会每 10 分钟落一条事件、可能每 10 分钟建一张售后工单。这里额外维护
 *    「当前正处于告警条件中」的活跃 key 集合（ruleId:objectType:objectId）：条件首次进入 →
 *    入集合并走原 raiseAlert 流程；条件持续成立且 key 已在集合中 → 直接返回（不通知、不落事件、
 *    不触发联动）；条件恢复（阈值不再满足 / 设备在线 / 实例恢复）→ 移除 key，下次再超限重新告警。
 *    10 分钟 countRecent 兜底保留，防进程重启后短时间内重复落事件。
 */
@Slf4j
@Component
public class AlertEvaluator {

    /** 去重窗口：同一规则同一对象 10 分钟内只落一条事件 */
    private static final int DEDUP_MINUTES = 10;
    private static final int LEVEL_DEFAULT = 2;
    private static final int CHANNEL_WECOM = 1;

    /**
     * 进程内活跃告警状态：key = ruleId + ":" + objectType + ":" + objectId。
     * 仅记录「当前条件仍成立」的对象；条件恢复即移除。多线程扫描下用 ConcurrentHashMap.newKeySet。
     */
    private final Set<String> activeAlerts = ConcurrentHashMap.newKeySet();

    @Resource
    private AlertRuleMapper alertRuleMapper;
    @Resource
    private AlertEventMapper alertEventMapper;
    @Resource
    private HaInstanceMapper haInstanceMapper;
    @Resource
    private DeviceMapper deviceMapper;
    @Resource
    private DeviceService deviceService;
    @Resource
    private HaClient haClient;
    @Resource
    private AlertNotifier alertNotifier;
    @Resource
    private LinkageService linkageService;

    /**
     * 在当前租户内跑一轮检测
     *
     * 调用方必须已经设置好租户上下文（AlertScanTask 用 TenantUtils.execute）。
     */
    public void evaluate() {
        List<AlertRuleDO> rules = alertRuleMapper.selectListEnabled();
        if (rules.isEmpty()) {
            return;
        }
        // 清理已停用/已删除规则遗留的活跃 key：否则规则重新启用后会被旧状态挡成「持续态」不告警
        Set<Long> enabledRuleIds = rules.stream().map(AlertRuleDO::getId).collect(Collectors.toSet());
        activeAlerts.removeIf(key -> {
            try {
                int colon = key.indexOf(':');
                return !enabledRuleIds.contains(Long.valueOf(key.substring(0, colon)));
            } catch (RuntimeException e) {
                return false;
            }
        });
        // 两个缓存的生命周期 = 本轮检测：同一实例的状态只拉一次、只探活一次
        Map<Long, Map<String, String>> snapshotCache = new HashMap<>();
        Set<Long> snapshotFailed = new HashSet<>();
        Map<Long, HaClient.TestResult> pingCache = new HashMap<>();

        for (AlertRuleDO rule : rules) {
            try {
                switch (rule.getType() == null ? -1 : rule.getType()) {
                    case AlertRuleDO.TYPE_INSTANCE_OFFLINE -> evaluateInstanceOffline(rule, pingCache);
                    case AlertRuleDO.TYPE_DEVICE_OFFLINE -> evaluateDeviceOffline(rule, snapshotCache, snapshotFailed);
                    case AlertRuleDO.TYPE_DEVICE_THRESHOLD -> evaluateDeviceThreshold(rule, snapshotCache, snapshotFailed);
                    default -> log.warn("[evaluate][规则({}) 类型 {} 不支持，跳过]", rule.getId(), rule.getType());
                }
            } catch (RuntimeException e) {
                // 一条规则的失败不能中断整轮：否则一个坏规则会让后面所有告警都哑火
                log.error("[evaluate][规则({}) 检测失败]", rule.getId(), e);
            }
        }
    }

    /** 实例离线：探活失败即告警 */
    private void evaluateInstanceOffline(AlertRuleDO rule, Map<Long, HaClient.TestResult> pingCache) {
        for (HaInstanceDO instance : resolveInstances(rule.getTargetId())) {
            // 地址都没配的实例不打网络请求（否则每轮都是一次必然超时的 5 秒等待），直接算不可用
            if (!StringUtils.hasText(instance.effectiveUrl())) {
                raiseAlert(rule, AlertEventDO.OBJECT_TYPE_INSTANCE, instance.getId(), instance.getName(),
                        "no_url", "HA 实例「" + instance.getName() + "」没有配置访问地址（baseUrl / accessUrl 都为空）");
                continue;
            }
            HaClient.TestResult result = pingCache.computeIfAbsent(instance.getId(), key -> ping(instance));
            if (result.isSuccess()) {
                // 实例恢复在线：清除活跃态，下次再离线才重新告警
                releaseAlert(rule, AlertEventDO.OBJECT_TYPE_INSTANCE, instance.getId());
                continue;
            }
            raiseAlert(rule, AlertEventDO.OBJECT_TYPE_INSTANCE, instance.getId(), instance.getName(),
                    "offline", "HA 实例「" + instance.getName() + "」不可用：" + describePing(result));
        }
    }

    /** 设备离线：HA 里状态为 unavailable，或实体已不存在 */
    private void evaluateDeviceOffline(AlertRuleDO rule,
                                       Map<Long, Map<String, String>> snapshotCache, Set<Long> snapshotFailed) {
        for (DeviceDO device : resolveDevices(rule.getTargetId())) {
            Map<String, String> snapshot = snapshotOf(device.getInstanceId(), snapshotCache, snapshotFailed);
            if (snapshot == null) {
                continue;
            }
            String state = snapshot.get(device.getEntityId());
            if (state != null && !"unavailable".equalsIgnoreCase(state.trim())) {
                // 设备在线：清除活跃态，下次再离线才重新告警
                releaseAlert(rule, AlertEventDO.OBJECT_TYPE_DEVICE, device.getId());
                continue;
            }
            String name = deviceName(device);
            String detail = state == null ? "HA 中已不存在该实体" : "状态为 " + state;
            raiseAlert(rule, AlertEventDO.OBJECT_TYPE_DEVICE, device.getId(), name,
                    state == null ? "not_found" : state, "设备「" + name + "」离线（" + detail + "）");
        }
    }

    /** 设备数值阈值：state 解析成 BigDecimal 再按 operator 比较（绝不用 double） */
    private void evaluateDeviceThreshold(AlertRuleDO rule,
                                         Map<Long, Map<String, String>> snapshotCache, Set<Long> snapshotFailed) {
        for (DeviceDO device : resolveDevices(rule.getTargetId())) {
            Map<String, String> snapshot = snapshotOf(device.getInstanceId(), snapshotCache, snapshotFailed);
            if (snapshot == null) {
                continue;
            }
            BigDecimal current = decimalOf(snapshot.get(device.getEntityId()));
            if (current == null) {
                // on / off / unavailable 不是数值：不判；同时清掉旧活跃态，避免恢复数值后被持续态挡住
                releaseAlert(rule, AlertEventDO.OBJECT_TYPE_DEVICE, device.getId());
                continue;
            }
            if (!compare(current, rule.getOperator(), rule.getThreshold())) {
                // 阈值条件已不再满足：恢复正常，清除活跃态，下次再超限重新告警
                releaseAlert(rule, AlertEventDO.OBJECT_TYPE_DEVICE, device.getId());
                continue;
            }
            String name = deviceName(device);
            raiseAlert(rule, AlertEventDO.OBJECT_TYPE_DEVICE, device.getId(), name, current.toPlainString(),
                    "设备「" + name + "」当前 " + current.toPlainString()
                            + "，满足规则 " + operatorSymbol(rule.getOperator()) + " "
                            + (rule.getThreshold() == null ? "-" : rule.getThreshold().toPlainString()));
        }
    }

    // ==================== 落事件 ====================

    /**
     * 去重 → 通知 → 落库
     *
     * 先通知再 insert：notify_status / notify_error 是事件上的列，
     * 一次 INSERT 就能写全，不需要「先插再改」（那张表按约定不更新）。
     *
     * 持续态短路：key 已在活跃集合中说明条件上一轮仍成立，本轮直接返回 —— 不通知、不落事件、
     * 不触发联动；只有首次进入条件才入集合并往下走。
     */
    private void raiseAlert(AlertRuleDO rule, int objectType, Long objectId, String objectName,
                            String triggerValue, String message) {
        String activeKey = activeKey(rule.getId(), objectType, objectId);
        if (!activeAlerts.add(activeKey)) {
            log.debug("[record][规则({}) 对象({}) 处于持续告警态，本轮跳过通知/落事件/联动]", rule.getId(), objectId);
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        Long recent = alertEventMapper.countRecent(rule.getId(), objectId, now.minusMinutes(DEDUP_MINUTES));
        if (recent != null && recent > 0) {
            log.debug("[record][规则({}) 对象({}) 在 {} 分钟内已告警过，跳过]", rule.getId(), objectId, DEDUP_MINUTES);
            return;
        }

        AlertEventDO event = new AlertEventDO();
        event.setRuleId(rule.getId());
        event.setRuleName(rule.getName());
        event.setObjectType(objectType);
        event.setObjectId(objectId);
        event.setObjectName(truncate(objectName, 128));
        event.setLevel(rule.getLevel() == null ? LEVEL_DEFAULT : rule.getLevel());
        event.setMessage(truncate(message, 512));
        event.setTriggerValue(truncate(triggerValue, 64));
        event.setCreateTime(now);
        if (rule.getNotifyChannel() != null && rule.getNotifyChannel() == CHANNEL_WECOM) {
            AlertNotifier.NotifyResult result = alertNotifier.sendText(buildNotifyText(rule, objectName, message));
            event.setNotifyStatus(result.getStatus());
            event.setNotifyError(truncate(result.getError(), 512));
        } else {
            event.setNotifyStatus(AlertEventDO.NOTIFY_NONE);
        }
        alertEventMapper.insert(event);
        log.info("[record][告警] 规则={} 对象={} 级别={} 通知状态={} 说明={}",
                rule.getName(), objectName, event.getLevel(), event.getNotifyStatus(), message);
        // 板块联动：严重告警 → 售后工单（默认关闭；内部已吞掉所有异常并走独立事务，不影响告警落库）
        linkageService.onAlertEvent(event);
    }

    private String buildNotifyText(AlertRuleDO rule, String objectName, String message) {
        return "【智能空间平台 IoT 告警】" + levelLabel(rule.getLevel()) + "\n"
                + "规则：" + rule.getName() + "\n"
                + "对象：" + (objectName == null ? "-" : objectName) + "\n"
                + "详情：" + message;
    }

    /** 活跃态 key：规则 + 对象类型 + 对象编号唯一确定一个告警条目 */
    private static String activeKey(Long ruleId, int objectType, Long objectId) {
        return ruleId + ":" + objectType + ":" + objectId;
    }

    /** 条件恢复：移除活跃态，允许下次超限重新走一次告警流程 */
    private void releaseAlert(AlertRuleDO rule, int objectType, Long objectId) {
        activeAlerts.remove(activeKey(rule.getId(), objectType, objectId));
    }

    // ==================== 取数与工具 ====================

    private List<HaInstanceDO> resolveInstances(Long targetId) {
        if (targetId == null) {
            return haInstanceMapper.selectListAll();
        }
        HaInstanceDO instance = haInstanceMapper.selectById(targetId);
        return instance == null ? List.of() : List.of(instance);
    }

    private List<DeviceDO> resolveDevices(Long targetId) {
        if (targetId == null) {
            // 只取判断要用的 4 列：attributes 是 jsonb，几千台设备全拉回来纯属浪费
            return deviceMapper.selectList(new LambdaQueryWrapperX<DeviceDO>()
                    .select(DeviceDO::getId, DeviceDO::getInstanceId,
                            DeviceDO::getEntityId, DeviceDO::getFriendlyName));
        }
        DeviceDO device = deviceMapper.selectById(targetId);
        return device == null || device.getInstanceId() == null ? List.of() : List.of(device);
    }

    /** 取某实例的状态快照，本轮内复用；拉过一次失败就记下，不再对同一实例反复超时 */
    private Map<String, String> snapshotOf(Long instanceId, Map<Long, Map<String, String>> cache, Set<Long> failed) {
        if (instanceId == null || failed.contains(instanceId)) {
            return null;
        }
        Map<String, String> cached = cache.get(instanceId);
        if (cached != null) {
            return cached;
        }
        try {
            Map<String, String> snapshot = deviceService.fetchStateSnapshot(instanceId);
            cache.put(instanceId, snapshot);
            return snapshot;
        } catch (RuntimeException e) {
            failed.add(instanceId);
            // 实例不通时只跳过它的设备规则：实例本身失联由「实例离线」规则负责报
            log.warn("[snapshotOf][实例({}) 拉取状态失败，本轮跳过其设备规则] {}", instanceId, e.getMessage());
            return null;
        }
    }

    private HaClient.TestResult ping(HaInstanceDO instance) {
        return haClient.ping(instance.effectiveUrl(), instance.getAccessToken());
    }

    private String describePing(HaClient.TestResult result) {
        return switch (result.getKind()) {
            case UNREACHABLE -> "网络不通或超时（" + result.getDetail() + "）";
            case TOKEN_INVALID -> "长期访问令牌失效（" + result.getDetail() + "）";
            case NOT_HA -> "地址有响应但不是 Home Assistant";
            case HTTP_ERROR -> "HA 返回 HTTP " + result.getHttpStatus();
            default -> "未知原因";
        };
    }

    private boolean compare(BigDecimal current, String operator, BigDecimal threshold) {
        if (current == null || threshold == null || operator == null) {
            return false;
        }
        int result = current.compareTo(threshold);
        return switch (operator) {
            case "gt" -> result > 0;
            case "gte" -> result >= 0;
            case "lt" -> result < 0;
            case "lte" -> result <= 0;
            case "eq" -> result == 0;
            default -> false;
        };
    }

    private String operatorSymbol(String operator) {
        return switch (operator == null ? "" : operator) {
            case "gt" -> ">";
            case "gte" -> ">=";
            case "lt" -> "<";
            case "lte" -> "<=";
            case "eq" -> "=";
            default -> operator;
        };
    }

    private BigDecimal decimalOf(String state) {
        if (!StringUtils.hasText(state)) {
            return null;
        }
        try {
            return new BigDecimal(state.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String levelLabel(Integer level) {
        return switch (level == null ? LEVEL_DEFAULT : level) {
            case 1 -> "提醒";
            case 3 -> "严重";
            default -> "警告";
        };
    }

    private String deviceName(DeviceDO device) {
        return StringUtils.hasText(device.getFriendlyName()) ? device.getFriendlyName() : device.getEntityId();
    }

    private String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - 3) + "...";
    }

}
