/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.ScenePreviewReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.SceneRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DispatchDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.SceneDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DispatchMapper;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpoint;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpointResolver;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaServiceClient;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import tools.jackson.databind.JsonNode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.*;

/**
 * 场景下发 Service 实现
 *
 * ============ 三条硬规则，改这个类之前请先读 ============
 *
 * 1) 记录先落库、再执行。
 *    创建时 status=0（待下发）+ payload 定稿，之后才逐条调 HA。这样即使执行到一半进程挂了，
 *    也能看到「有一条下发记录卡在待下发/下发中」，而不是「什么都没发生」。
 *
 * 2) 串行 + 整体 60 秒 deadline。
 *    动作之间有先后依赖（先降窗帘再开灯），并发执行顺序不可控，所以必须一条一条来。
 *    delayMs 是「相对上一条执行完的等待」，用 Thread.sleep 实现，但睡眠时间会被剩余预算截断，
 *    保证不会出现「睡够 5 秒后已经超时还在发」。
 *    每条动作执行前都检查 deadline，超时后剩余动作直接记为失败（错误写明「整体超时」），
 *    不让一个卡住的设备把整个请求拖死。
 *
 * 3) 刻意**不加** @Transactional。
 *    一次下发要发最多 60 秒的 HTTP 请求，包在一个事务里会长时间占着数据库连接，
 *    而且事务回滚会把「已经真实发给 HA 的动作」的审计记录一起抹掉 —— 与审计要求正好相反。
 *    这里的每条 DB 写入都是单语句，本身就是原子的。
 */
@Service
@Validated
@Slf4j
public class DispatchServiceImpl implements DispatchService {

    /** 下发状态 */
    private static final int STATUS_PENDING = 0;
    private static final int STATUS_DISPATCHING = 1;
    private static final int STATUS_SUCCESS = 2;
    private static final int STATUS_PARTIAL_FAILED = 3;
    private static final int STATUS_ALL_FAILED = 4;

    /** 整体超时：一次下发从开始执行算起，最多 60 秒 */
    private static final long TOTAL_TIMEOUT_MS = 60_000L;
    /** error_msg 列是 varchar(1024) */
    private static final int ERROR_MSG_MAX_LENGTH = 1024;

    @Resource
    private DispatchMapper dispatchMapper;
    @Resource
    private SceneService sceneService;
    @Resource
    private HaServiceClient haServiceClient;
    @Resource
    private cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper deviceMapper;
    @Resource
    private InstanceGrantService instanceGrantService;

    /**
     * 连接信息解析器（当前由实例模块的 HaInstanceServiceImpl 实现）
     *
     * 用 List 而不是单个注入：万一以后有人加一个带缓存/带代理的装饰实现，
     * 逻辑不用改，按显式 @Order 取第一个即可。
     */
    @Autowired
    private List<HaEndpointResolver> haEndpointResolvers;

    // ==================== 下发 ====================

    @Override
    public Long dispatch(DispatchReqVO reqVO) {
        return doDispatch(reqVO, true);
    }

    @Override
    public Long dispatchBySystem(DispatchReqVO reqVO) {
        return doDispatch(reqVO, false);
    }

    /**
     * 下发主流程
     *
     * @param checkGrant 是否需要实例授权校验。人触发的入口（dispatch / retry）传 true；
     *                   定时任务（scene trigger）传 false —— 它没有登录人，见 DispatchService#dispatchBySystem
     */
    private Long doDispatch(DispatchReqVO reqVO, boolean checkGrant) {
        if (reqVO.getSceneId() == null) {
            throw exception(DISPATCH_SCENE_REQUIRED);
        }
        if (reqVO.getInstanceId() == null) {
            throw exception(DISPATCH_INSTANCE_REQUIRED);
        }
        // 能看见 ≠ 能动手：只有「查看」级授权的账号不许批量下发。
        // 单设备控制在 DeviceService 里有同样的校验，这里之前漏了 ——
        // 结果是只读账号只要角色上带 saas:iot:scene:dispatch，
        // 就能对「只能看」的实例一次性下发几十条命令。
        if (checkGrant) {
            validateCanControl(reqVO.getInstanceId());
        }
        // 只有已发布的场景能下发（草稿/已停用都会被拦下）
        sceneService.validateSceneDispatchable(reqVO.getSceneId());
        if (!checkGrant) {
            // 系统下发（定时触发）没有登录人，但不能因此绕过实例归属：
            // 按场景创建人判定，创建人的授权被回收后，已发布场景必须停止下发。
            validateSystemDispatchAllowed(reqVO.getSceneId(), reqVO.getInstanceId());
        }

        // 与预览走同一条路径：变量替换后的 payload 就是真正要发出去的内容
        ScenePreviewReqVO previewReqVO = new ScenePreviewReqVO();
        previewReqVO.setId(reqVO.getSceneId());
        previewReqVO.setVars(reqVO.getVariables());
        SceneRespVO preview = sceneService.preview(previewReqVO);
        String payload = preview.getPayload();

        DispatchDO record = new DispatchDO();
        record.setSceneId(reqVO.getSceneId());
        record.setInstanceId(reqVO.getInstanceId());
        record.setProjectId(reqVO.getProjectId());
        record.setPayload(payload);
        record.setStatus(STATUS_PENDING);
        record.setTotalActions(preview.getActionCount() == null ? 0 : preview.getActionCount());
        record.setSuccessActions(0);
        record.setFailedActions(0);
        record.setOperator(currentOperator());
        record.setDispatchedAt(LocalDateTime.now());
        // 这一步必须落在执行之前：审计要的是「发过什么」，而不是「发成功了什么」
        dispatchMapper.insert(record);

        execute(record);
        return record.getId();
    }

    @Override
    public Long retry(Long id) {
        DispatchDO origin = getDispatch(id);
        // 重试也是「真发命令」，同样要过控制权校验；
        // 而且要看**原记录**的实例 —— 账号的授权可能在这期间被降级/回收
        validateCanControl(origin.getInstanceId());
        if (!Integer.valueOf(STATUS_PARTIAL_FAILED).equals(origin.getStatus())
                && !Integer.valueOf(STATUS_ALL_FAILED).equals(origin.getStatus())) {
            throw exception(DISPATCH_NOT_RETRYABLE, statusLabel(origin.getStatus()));
        }

        DispatchDO retry = new DispatchDO();
        retry.setSceneId(origin.getSceneId());
        retry.setInstanceId(origin.getInstanceId());
        retry.setProjectId(origin.getProjectId());
        // 复用原 payload，而不是按现在的场景定义重新生成：
        // 重试的语义是「把当时那批动作再发一次」，场景后来改过也不该影响这次重试
        retry.setPayload(origin.getPayload());
        retry.setStatus(STATUS_PENDING);
        retry.setTotalActions(origin.getTotalActions());
        retry.setSuccessActions(0);
        retry.setFailedActions(0);
        retry.setOperator(currentOperator());
        retry.setRemark("重试自 #" + id);
        retry.setDispatchedAt(LocalDateTime.now());
        dispatchMapper.insert(retry);

        execute(retry);
        return retry.getId();
    }

    /**
     * 逐条执行并回填结果
     *
     * 单条失败不中断：一条灯没开不代表窗帘也不该拉，尽量把能做的做完，
     * 最后按成功/失败比例给整体状态（全成功 2 / 部分失败 3 / 全失败 4）。
     */
    private void execute(DispatchDO record) {
        List<JsonNode> actions = parseActions(record.getPayload());
        if (actions.isEmpty()) {
            // payload 是自己写进去的，走到这里说明历史数据坏了：整批记失败，别静悄悄当作「成功 0 条」
            markDispatching(record.getId());
            finish(record.getId(), STATUS_ALL_FAILED, 0,
                    record.getTotalActions() == null ? 0 : record.getTotalActions(),
                    new ArrayList<>(), "下发的动作内容为空或无法解析，请检查场景定义");
            return;
        }
        int total = actions.size();
        markDispatching(record.getId());
        long startAll = System.currentTimeMillis();

        HaEndpoint endpoint;
        try {
            endpoint = resolveEndpoint(record.getInstanceId());
        } catch (ServiceException e) {
            // 实例不存在 / 没配令牌：一条都没发出去，整批失败，并把业务原话留给用户
            log.warn("[execute][下发记录({}) 解析 HA 实例({}) 失败] {}", record.getId(), record.getInstanceId(),
                    e.getMessage());
            finish(record.getId(), STATUS_ALL_FAILED, 0, total, new ArrayList<>(), e.getMessage());
            return;
        } catch (RuntimeException e) {
            // 非业务异常，典型是 iot_ha_instance 表还没建、数据库连接抖动。
            // 这里必须兜住：否则异常会把请求打成 500，而记录还卡在「下发中」——
            // 一条永远处于执行中的审计记录，比一条明确写着「读不到连接信息」的失败记录糟糕得多。
            // 注意：不要把 e.getMessage() 原样塞进 error_msg（可能是一长串 SQL），详细原因只进日志。
            log.error("[execute][下发记录({}) 读取 HA 实例({}) 连接信息异常]", record.getId(),
                    record.getInstanceId(), e);
            finish(record.getId(), STATUS_ALL_FAILED, 0, total, new ArrayList<>(),
                    "读取 HA 实例连接信息失败，请确认「HA 实例」已配置且实例表已初始化（详细原因见服务端日志）");
            return;
        }

        // 先取一次本实例的设备实体集合，用于「实体是否存在」的本地校验。
        // 为什么要这道校验：HA 对不存在的 entity_id 调服务**也返回 200**
        // （服务调用不校验实体匹配，只是没人响应）。实测下发 light.turn_on 到
        // light.this_entity_does_not_exist_xyz，HA 照样 200，我们会误判成功。
        // 用户拼错一个字母，界面上显示「下发成功」但灯没亮 —— 这种假成功最难排查。
        Set<String> knownEntities = loadKnownEntities(record.getInstanceId());

        long deadline = System.currentTimeMillis() + TOTAL_TIMEOUT_MS;
        List<Map<String, Object>> results = new ArrayList<>(total);
        int successCount = 0;
        int failedCount = 0;

        for (JsonNode action : actions) {
            Map<String, Object> item = new LinkedHashMap<>();
            String entityId = textOf(action, "entityId");
            String domain = textOf(action, "domain");
            String service = textOf(action, "service");
            item.put("entityId", entityId);
            item.put("domain", domain);
            item.put("service", service);

            // 0) 实体必须在本地设备库里，否则不许发
            if (!knownEntities.isEmpty() && !knownEntities.contains(entityId)) {
                failedCount++;
                appendFailure(item, "设备库中没有该实体（" + entityId + "），请先在「设备列表」同步，或检查 entityId 是否拼错");
                results.add(item);
                continue;
            }

            // 1) 先等上一条的执行间隔。delayMs 是相对上一条「执行完」的等待时间
            long delayMs = action.path("delayMs").asLong(0L);
            if (delayMs > 0) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) {
                    failedCount++;
                    appendFailure(item, "整体超时（60 秒），本条未执行");
                    results.add(item);
                    continue;
                }
                // 睡眠时间不许超过剩余预算，否则「睡完已经超时」还要再发一条
                sleepQuietly(Math.min(delayMs, remaining));
            }

            // 2) 执行前再检查一次 deadline
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                failedCount++;
                appendFailure(item, "整体超时（60 秒），本条未执行");
                results.add(item);
                continue;
            }

            long start = System.currentTimeMillis();
            HaServiceClient.HaCallResult result = haServiceClient.callService(
                    endpoint, domain, service, entityId, action.get("data"),
                    (int) Math.min(remaining, Integer.MAX_VALUE));
            long costMs = System.currentTimeMillis() - start;

            if (result.isSuccess()) {
                successCount++;
                item.put("success", true);
                item.put("error", null);
                item.put("costMs", costMs);
            } else {
                failedCount++;
                item.put("success", false);
                item.put("error", result.getError());
                item.put("costMs", costMs);
                item.put("httpStatus", result.getHttpStatus());
            }
            results.add(item);
        }

        int status;
        if (failedCount == 0) {
            status = STATUS_SUCCESS;
        } else if (successCount == 0) {
            status = STATUS_ALL_FAILED;
        } else {
            status = STATUS_PARTIAL_FAILED;
        }
        long cost = System.currentTimeMillis() - startAll;
        String errorMsg = buildErrorMsg(results, failedCount);
        finish(record.getId(), status, successCount, failedCount, results, errorMsg);
        log.info("[execute][下发记录({}) 完成] status={} 成功={} 失败={} 耗时={}ms",
                record.getId(), status, successCount, failedCount, cost);
    }

    private void appendFailure(Map<String, Object> item, String error) {
        item.put("success", false);
        item.put("error", error);
        item.put("costMs", 0);
    }

    // ==================== 记录读写 ====================

    @Override
    public DispatchDO getDispatch(Long id) {
        if (id == null) {
            throw exception(DISPATCH_NOT_EXISTS);
        }
        DispatchDO dispatch = dispatchMapper.selectById(id);
        if (dispatch == null) {
            throw exception(DISPATCH_NOT_EXISTS);
        }
        return dispatch;
    }

    @Override
    public PageResult<DispatchDO> getDispatchPage(DispatchPageReqVO pageReqVO) {
        return dispatchMapper.selectPage(pageReqVO);
    }

    /** 待下发 → 下发中。带 status 前置条件，重复调用不会覆盖别人已经回填的结果 */
    private void markDispatching(Long id) {
        DispatchDO updateObj = new DispatchDO();
        updateObj.setStatus(STATUS_DISPATCHING);
        dispatchMapper.update(updateObj, new LambdaUpdateWrapper<DispatchDO>()
                .eq(DispatchDO::getId, id)
                .eq(DispatchDO::getStatus, STATUS_PENDING));
    }

    /**
     * 回填执行结果 —— 这是整张表唯一允许的更新
     *
     * WHERE 里带上 status = 下发中，等于在 SQL 层保证「只能写一次」：
     * 并发重试/重复回调都不会出现两段结果互相覆盖。
     *
     * 这里用「实体 + 条件更新」而不是 updateWrapper.set(...)：
     * result 是 jsonb，set(...) 生成的是普通字符串参数，PG 会报
     * "column result is of type jsonb but expression is of type character varying"；
     * 只有走实体字段才会用上 @TableField 里注册的 JsonbTypeHandler。
     */
    private void finish(Long id, int status, int successCount, int failedCount,
                        List<Map<String, Object>> results, String errorMsg) {
        DispatchDO updateObj = new DispatchDO();
        updateObj.setStatus(status);
        updateObj.setSuccessActions(successCount);
        updateObj.setFailedActions(failedCount);
        updateObj.setResult(JsonUtils.toJsonString(results));
        updateObj.setErrorMsg(truncate(errorMsg, ERROR_MSG_MAX_LENGTH));
        updateObj.setFinishedAt(LocalDateTime.now());
        dispatchMapper.update(updateObj, new LambdaUpdateWrapper<DispatchDO>()
                .eq(DispatchDO::getId, id)
                .eq(DispatchDO::getStatus, STATUS_DISPATCHING));
    }

    // ==================== 工具 ====================

    /**
     * 取 HA 连接信息
     *
     * 安全提醒：返回的 token 是**明文长期访问令牌**，从这一行往下都不许出现在日志、
     * error_msg、result 里 —— 它等同于这家店的 HA 管理员口令。
     */
    /**
     * 取本实例在设备库里的实体集合
     *
     * 为空时（还没同步过设备）**不拦截** —— 那种情况下用户显然刚配好实例就试下发，
     * 直接全判失败会让人以为功能坏了。宁可放过，也不要在空库时假装校验。
     */
    private Set<String> loadKnownEntities(Long instanceId) {
        try {
            List<cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO> devices =
                    deviceMapper.selectList(new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO>()
                            .eq(cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO::getInstanceId, instanceId)
                            .select(cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO::getEntityId));
            Set<String> set = new HashSet<>(devices.size());
            for (cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO d : devices) {
                if (d.getEntityId() != null) {
                    set.add(d.getEntityId());
                }
            }
            return set;
        } catch (RuntimeException e) {
            // 校验是「锦上添花」，查不到就跳过校验，不要因此阻断下发
            log.warn("[loadKnownEntities][实例({}) 读取设备库失败，跳过实体存在性校验]", instanceId, e);
            return Set.of();
        }
    }

    private HaEndpoint resolveEndpoint(Long instanceId) {
        if (haEndpointResolvers == null || haEndpointResolvers.isEmpty()) {
            throw exception(HA_ENDPOINT_NOT_CONFIGURED, instanceId);
        }
        return haEndpointResolvers.get(0).resolve(instanceId);
    }

    /**
     * 控制权校验（授权级别 ≥ 控制）
     *
     * 语义全部交给 InstanceGrantService.canControl：
     *   null（超管 / 未配授权）= 放行，能否动手由角色权限点决定；
     *   其余情况要求授权级别达到「控制」。这里不自己判 Set，避免漏掉 null 分支。
     */
    private void validateCanControl(Long instanceId) {
        if (!instanceGrantService.canControl(SecurityFrameworkUtils.getLoginUserId(), instanceId)) {
            throw exception(GRANT_NO_CONTROL);
        }
    }

    /**
     * 系统下发的实例归属校验
     *
     * 场景的 creator 是创建人账号 id（BaseDO 自动写）。创建人对目标实例还有控制权才放行：
     * 授权被降级/回收后，定时任务不能继续替这个账号发命令。
     * creator 为空或不是数字（历史数据/系统种子数据）时放行，避免升级后老场景全部罢工。
     */
    private void validateSystemDispatchAllowed(Long sceneId, Long instanceId) {
        SceneDO scene = sceneService.getScene(sceneId);
        if (scene == null || !StringUtils.hasText(scene.getCreator())) {
            return;
        }
        Long creatorId;
        try {
            creatorId = Long.parseLong(scene.getCreator().trim());
        } catch (NumberFormatException e) {
            return;
        }
        if (!instanceGrantService.canControl(creatorId, instanceId)) {
            log.warn("[validateSystemDispatchAllowed][场景({}) 创建人({}) 已无实例({}) 控制权，拒绝下发]",
                    sceneId, creatorId, instanceId);
            throw exception(GRANT_NO_CONTROL);
        }
    }

    private List<JsonNode> parseActions(String payload) {
        List<JsonNode> actions = new ArrayList<>();
        JsonNode root;
        try {
            root = JsonUtils.parseTree(payload);
        } catch (RuntimeException e) {
            // payload 是自己写进去的，能坏只可能是历史数据，这时整批失败比抛异常好排查
            log.error("[parseActions][payload 不是合法 JSON] {}", truncate(payload, 200), e);
            return actions;
        }
        JsonNode actionsNode = root == null ? null : root.get("actions");
        if (actionsNode == null || !actionsNode.isArray()) {
            return actions;
        }
        actionsNode.forEach(actions::add);
        return actions;
    }

    private String textOf(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    /**
     * 汇总错误信息：第一条失败原因 + 失败条数
     *
     * 只取第一条，是因为业主真正会看的就是「为什么没反应」；后面几十条同因失败堆在一起反而看不清。
     */
    private String buildErrorMsg(List<Map<String, Object>> results, int failedCount) {
        if (failedCount == 0) {
            return null;
        }
        String firstError = null;
        for (Map<String, Object> item : results) {
            Object error = item.get("error");
            if (error != null && StringUtils.hasText(error.toString())) {
                firstError = error.toString();
                break;
            }
        }
        if (firstError == null) {
            return failedCount + " 条动作失败";
        }
        return truncate(failedCount + " 条动作失败，首个错误：" + firstError, ERROR_MSG_MAX_LENGTH);
    }

    private String statusLabel(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case STATUS_PENDING -> "待下发";
            case STATUS_DISPATCHING -> "下发中";
            case STATUS_SUCCESS -> "成功";
            case STATUS_PARTIAL_FAILED -> "部分失败";
            case STATUS_ALL_FAILED -> "全部失败";
            default -> "未知(" + status + ")";
        };
    }

    private String currentOperator() {
        String nickname = SecurityFrameworkUtils.getLoginUserNickname();
        if (StringUtils.hasText(nickname)) {
            return nickname;
        }
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        return userId == null ? "system" : String.valueOf(userId);
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            // 恢复中断标记，让上层（比如请求超时取消）能感知到
            Thread.currentThread().interrupt();
        }
    }

    private String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - 3) + "...";
    }

}
