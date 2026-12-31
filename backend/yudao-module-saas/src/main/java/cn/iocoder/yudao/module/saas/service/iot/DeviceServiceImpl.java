/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import org.springframework.beans.factory.annotation.Autowired;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaServiceClient;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceControlRespVO;
import tools.jackson.databind.JsonNode;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpoint;
import cn.hutool.http.HttpException;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceBindReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DevicePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceStatisticsRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceSyncRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceUpdateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DeviceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.product.ProductDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.product.ProductMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_BATCH_BIND_EMPTY;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_ENTITY_NOT_FOUND;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_INSTANCE_REQUIRED;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_NOT_EXISTS;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_STATE_REFRESH_FAILED;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_SYNC_FAILED;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_TOKEN_MISSING;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_CONTROL_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.GRANT_NO_CONTROL;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.GRANT_NO_ACCESS;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_CONTROL_SERVICE_INVALID;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_CONTROL_PARAM_OUT_OF_RANGE;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.DEVICE_CONTROL_NO_ENDPOINT;
import static cn.iocoder.yudao.module.saas.enums.ErrorCodeConstants.PRODUCT_NOT_EXISTS;

/**
 * 设备实体 Service 实现
 *
 * 三个关键点，改代码前先读这段：
 *
 * 1. 状态影子 ≠ 实时状态
 *    本地 iot_device.state 是「最后一次同步/刷新时的快照」。HA 里灯被开了，
 *    本地这份不会变，除非有人点同步或刷新。列表页读它是为了不让后台把 HA 打爆，
 *    任何需要「现在到底是不是开着」的逻辑，必须先 refreshState 再判断。
 *
 * 2. 同步用白名单而不是黑名单
 *    HA 的 /api/states 会返回 person / zone / automation / script / scene / sun /
 *    weather / update / device_tracker 等一堆「不是设备」的实体。
 *    这里用 SUPPORTED_DOMAINS 白名单：不在名单里的统统 skipped。
 *    白名单的好处是新装的集成（比如 notify、calendar）不会因为没人记得加黑名单
 *    就悄悄污染设备列表；代价是新增支持的域要改一次代码，这个取舍是故意的。
 *
 * 3. 同步绝不能覆盖本地维护字段
 *    productId / projectId / roomName / remark / areaName 是把 HA 实体挂到
 *    「方案里的产品 / 项目的房间」的唯一线索。同步时构造的更新对象里根本没有这些字段，
 *    配合 MyBatis-Plus「只更新非空字段」，天然不会被刷掉。
 *    不要图省事用 BeanUtils 把整个 DO 拷过去更新，那样一同步关联就全没了。
 */
@Service
@Validated
@Slf4j
public class DeviceServiceImpl implements DeviceService {

    /**
     * 允许同步的域（白名单）
     *
     * 10 个域覆盖了智能空间实际会装的设备：灯/开关/窗帘/空调/风扇/影音/传感器/门磁/门锁/扫地机。
     * 想加新域（比如 humidifier）在这里加一个字符串即可，同步逻辑不用动。
     */
    private static final Set<String> SUPPORTED_DOMAINS = Set.of(
            "light", "switch", "cover", "climate", "fan",
            "media_player", "sensor", "binary_sensor", "lock", "vacuum");

    /** HA 认为实体不可用的状态值 */
    private static final String HA_STATE_UNAVAILABLE = "unavailable";

    /** 单次 HTTP 超时（毫秒）：HA 在内网，10 秒还没响应基本就是挂了 */
    private static final int HA_HTTP_TIMEOUT_MS = 10_000;

    /** 批量写库的分片大小，PG 单条 SQL 参数上限是 65535，30 列 * 200 行还在安全区 */
    private static final int BATCH_SIZE = 200;

    @Resource
    private DeviceMapper deviceMapper;
    @Resource
    private HaInstanceService haInstanceService;
    @Resource
    private InstanceGrantService instanceGrantService;

    @Resource
    private cn.iocoder.yudao.module.saas.service.iot.ha.HaVirtualDeviceService haVirtualDeviceService;
    @Resource
    private ProductMapper productMapper;
    /** 只用来回写「同步成功 = 实例在线」，不改实例的其它字段 */
    @Resource
    private cn.iocoder.yudao.module.saas.dal.mysql.iot.HaInstanceMapper haInstanceMapper;
    @Resource
    private ProjectMapper projectMapper;
    @Resource
    private HaServiceClient haServiceClient;
    @Autowired
    private java.util.List<cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpointResolver> haEndpointResolvers;

    // ==================== 同步 ====================

    /**
     * 同步设备
     *
     * 事务边界说明：HTTP 拉取也在事务内，意味着有一次最长 10 秒的「抱着连接等网络」。
     * 这是有意的取舍 —— 同步由管理员手动触发、频率极低，
     * 换来的是「批量写入 + 离线标记」要么全成要么全不成，不会留下半批数据。
     * 如果以后要做定时同步（多实例并发），应该先把 HTTP 挪到事务外，再回调一个带事务的私有步骤。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public DeviceSyncRespVO syncDevices(Long instanceId) {
        long start = System.currentTimeMillis();
        HaInstanceDO instance = getInstanceRequired(instanceId);
        // 授权校验必须在打 HA 之前：只被授权看 A 实例的账号，传 B 的实例编号
        // 就能把 B 的几千台设备同步（并改写）进本地库 —— 这是本模块最严重的越权入口
        validateInstanceAccessible(instanceId);
        /*
         * 虚拟实例（virtual://）没有 HA 可拉：它的设备状态由 HaVirtualDeviceService 在
         * 下发时直接写库，本来就是「已同步」的。这里直接返回 0 变更，
         * 不抛异常 —— 点「同步设备」报错会让人以为系统坏了，而实际是这套数据不需要同步。
         */
        if (haVirtualDeviceService.isVirtual(instance.effectiveUrl())) {
            log.info("[syncDevices][实例({} {}) 是虚拟实例，跳过同步]", instanceId, instance.getName());
            DeviceSyncRespVO skippedResp = new DeviceSyncRespVO();
            skippedResp.setTotal(0);
            skippedResp.setInserted(0);
            skippedResp.setUpdated(0);
            skippedResp.setSkipped(0);
            skippedResp.setDurationMs(System.currentTimeMillis() - start);
            return skippedResp;
        }

        List<JSONObject> states = fetchStateList(instance);
        // 区域映射：REST /api/states 不含 area，得用 /api/template 让 HA 侧算好再返回。
        // 失败不阻断同步 —— 拿不到 area 只是位置显示「未分配」，设备还是得同步进来。
        Map<String, String> areaMap = fetchAreaMap(instance);

        // 一次性把本实例的现有设备捞进内存：{entityId -> DO}
        // 不能拿到一条 HA 实体就 select 一次库，200+ 实体就是 200+ 次往返
        List<DeviceDO> existList = deviceMapper.selectListByInstanceId(instanceId);
        Map<String, DeviceDO> existMap = existList.stream()
                .collect(Collectors.toMap(DeviceDO::getEntityId, Function.identity(), (a, b) -> a));
        Set<String> haEntityIds = new HashSet<>(states.size());

        List<DeviceDO> toInsert = new ArrayList<>();
        List<DeviceDO> toUpdate = new ArrayList<>();
        int skipped = 0;
        LocalDateTime now = LocalDateTime.now();

        for (JSONObject item : states) {
            String entityId = item.getStr("entity_id");
            if (!StringUtils.hasText(entityId)) {
                skipped++;
                continue;
            }
            String domain = resolveDomain(entityId);
            // 只填空值：areaName 一旦有了值（不管是 HA 同步来的还是人工填的）就不再覆盖，
            // 否则用户手工改过的位置会在下次同步被刷回去
            String haArea = areaMap.get(entityId);
            if (!SUPPORTED_DOMAINS.contains(domain)) {
                // person / automation / sun / weather / update / device_tracker ... 都不是设备
                skipped++;
                continue;
            }
            JSONObject attributes = item.getJSONObject("attributes");
            // sensor 域要再细分：HA 的 sensor 是大杂烩，混着大量「不是设备」的元数据
            if ("sensor".equals(domain) && !isMeaningfulSensor(entityId, attributes)) {
                skipped++;
                continue;
            }
            haEntityIds.add(entityId);
            DeviceDO exist = existMap.get(entityId);
            if (exist == null) {
                DeviceDO device = new DeviceDO();
                device.setInstanceId(instanceId);
                device.setEntityId(entityId);
                device.setDomain(domain);
                // 新增时把 HA 的 friendly_name 落下来作为初始显示名
                device.setFriendlyName(truncate(attributes == null ? null : attributes.getStr("friendly_name"), 128));
                // 新增时直接用 HA 的区域；拿不到就留空，由用户手工填
                if (StringUtils.hasText(haArea)) {
                    device.setAreaName(truncate(haArea, 64));
                }
                applyHaFields(device, item, attributes, now, true);
                toInsert.add(device);
            } else {
                DeviceDO update = new DeviceDO();
                update.setId(exist.getId());
                // 只塞 HA 侧的字段，本地维护字段（产品/项目/房间/备注）一个都不碰
                applyHaFields(update, item, attributes, now, false);
                // 区域是唯一例外：本地为空时补上 HA 的值（否则永远是「未分配位置」），
                // 但只要本地已经有值（不管谁填的）就不覆盖 —— 那是人工确认过的
                if (!StringUtils.hasText(exist.getAreaName()) && StringUtils.hasText(haArea)) {
                    update.setAreaName(truncate(haArea, 64));
                }
                toUpdate.add(update);
            }
        }

        // 分片批量写：insert 与 update 各走一次批量，别在 for 里 insert
        if (!toInsert.isEmpty()) {
            deviceMapper.insertBatch(toInsert, BATCH_SIZE);
        }
        if (!toUpdate.isEmpty()) {
            deviceMapper.updateBatch(toUpdate, BATCH_SIZE);
        }

        // HA 里已经不存在、但本地还留着的实体：不做物理删除，只标记不可用。
        // 理由：删了会把手工挂好的产品/项目关联一起删掉，而「设备暂时离线 5 分钟」很常见。
        int offline = markMissingOffline(existMap, haEntityIds);
        if (offline > 0) {
            log.info("[syncDevices] 实例 {} 有 {} 个实体在 HA 里已不存在，已标记为不可用", instanceId, offline);
        }

        DeviceSyncRespVO resp = new DeviceSyncRespVO();
        resp.setTotal(states.size());
        resp.setInserted(toInsert.size());

        // 能拉到 973 个实体，说明这个实例当下是通的 —— 顺手把「在线」写回去。
        // 不写的话会出现很别扭的情况：设备同步成功了 342 台，
        // 实例列表和看板却还显示「未连接」，用户会以为哪里坏了。
        // 只动 status / last_heartbeat / last_error 三列，不碰用户配的地址与令牌。
        try {
            cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO heartbeat =
                    new cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO();
            heartbeat.setId(instanceId);
            heartbeat.setStatus(1);
            heartbeat.setLastHeartbeat(now);
            haInstanceMapper.updateById(heartbeat);
            // last_error 是上次失败的残留，成功了要清掉（updateById 会跳过 null，
            // 所以这里用 UpdateWrapper 显式置空）
            haInstanceMapper.update(null,
                    new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO>()
                            .eq(cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO::getId, instanceId)
                            .set(cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO::getLastError, null));
        } catch (RuntimeException e) {
            log.warn("[syncDevices][实例({}) 回写在线状态失败，不影响同步结果]", instanceId, e);
        }
        resp.setUpdated(toUpdate.size());
        resp.setSkipped(skipped);
        resp.setDurationMs(System.currentTimeMillis() - start);
        log.info("[syncDevices] 实例 {} 同步完成：HA 返回 {} 条，新增 {}，更新 {}，跳过 {}，耗时 {} ms",
                instanceId, resp.getTotal(), resp.getInserted(), resp.getUpdated(), resp.getSkipped(),
                resp.getDurationMs());
        return resp;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refreshState(Long instanceId, String entityId) {
        if (!StringUtils.hasText(entityId)) {
            throw exception(DEVICE_STATE_REFRESH_FAILED, "entityId 不能为空");
        }
        // 刷新既会打对方的 HA，又会在本地 insert 一条设备行（见下面 exist == null 分支），
        // 所以必须校验授权，否则未授权账号能借这个接口探测/污染别人的实例
        validateInstanceAccessible(instanceId);
        HaInstanceDO instance = getInstanceRequired(instanceId);
        /*
         * 虚拟实例没有 HA 可回读：它的状态是控制时由 HaVirtualDeviceService 直接写进库的，
         * 再发一次 GET virtual://... 必然失败 —— 白跑一次注定失败的请求，
         * 还会让 /refresh-state 接口给用户报「无法连接 virtual://」。
         * 与 syncDevices 的处理保持一致：虚拟实例不需要外部同步。
         */
        if (haVirtualDeviceService.isVirtual(instance.effectiveUrl())) {
            log.debug("[refreshState][实例({}) 是虚拟实例，状态由虚拟通道维护，跳过回读]", instanceId);
            return;
        }
        JSONObject item = fetchSingleState(instance, entityId);
        JSONObject attributes = item.getJSONObject("attributes");
        LocalDateTime now = LocalDateTime.now();

        DeviceDO exist = deviceMapper.selectByInstanceIdAndEntityId(instanceId, entityId);
        if (exist == null) {
            // 本地还没有这条（比如刚在 HA 里配对完还没同步过），顺势补一条，
            // 免得用户点刷新得到「设备不存在」这种莫名其妙的提示
            DeviceDO device = new DeviceDO();
            device.setInstanceId(instanceId);
            device.setEntityId(entityId);
            device.setDomain(resolveDomain(entityId));
            device.setFriendlyName(truncate(attributes == null ? null : attributes.getStr("friendly_name"), 128));
            applyHaFields(device, item, attributes, now, true);
            deviceMapper.insert(device);
            return;
        }
        DeviceDO update = new DeviceDO();
        update.setId(exist.getId());
        applyHaFields(update, item, attributes, now, false);
        deviceMapper.updateById(update);
    }

    @Override
    public Map<String, String> fetchStateSnapshot(Long instanceId) {
        if (instanceId == null) {
            throw exception(DEVICE_INSTANCE_REQUIRED);
        }
        HaInstanceDO instance = haInstanceService.validateInstanceExists(instanceId);
        /*
         * 虚拟实例（virtual://）没有 HA 可回读、也不需要长期访问令牌：设备状态在控制时由
         * HaVirtualDeviceService 直接写入 iot_device.state，这里直接以本地影子表作为快照。
         * 必须先于令牌校验（getInstanceRequired 会因虚拟实例没有 access_token 直接抛错），
         * 否则告警评估（AlertEvaluator.snapshotOf）整轮跳过设备规则，严重告警无法触发联动建单。
         */
        if (haVirtualDeviceService.isVirtual(instance.effectiveUrl())) {
            List<DeviceDO> devices = deviceMapper.selectListByInstanceId(instanceId);
            Map<String, String> snapshot = new HashMap<>(devices.size());
            for (DeviceDO device : devices) {
                if (StringUtils.hasText(device.getEntityId())) {
                    snapshot.put(device.getEntityId(), device.getState());
                }
            }
            log.debug("[fetchStateSnapshot] 实例 {} 是虚拟实例，使用本地状态 {} 个实体", instanceId, snapshot.size());
            return snapshot;
        }
        // 真实 HA：沿用原来的令牌 / 地址校验
        if (!StringUtils.hasText(instance.getAccessToken())) {
            throw exception(DEVICE_TOKEN_MISSING);
        }
        if (!StringUtils.hasText(instance.effectiveUrl())) {
            throw exception(DEVICE_SYNC_FAILED, "实例地址为空，请先到「HA 实例」里配置地址");
        }
        List<JSONObject> states = fetchStateList(instance);
        Map<String, String> snapshot = new HashMap<>(states.size());
        for (JSONObject item : states) {
            String entityId = item.getStr("entity_id");
            if (!StringUtils.hasText(entityId)) {
                continue;
            }
            // 原样放 state：数值解析（BigDecimal）交给调用方，这里不做任何"翻译"
            snapshot.put(entityId, item.getStr("state"));
        }
        log.debug("[fetchStateSnapshot] 实例 {} 拉取 {} 个实体状态", instanceId, snapshot.size());
        return snapshot;
    }

    // ==================== 查询 ====================

    @Override
    public PageResult<DeviceRespVO> getDevicePage(DevicePageReqVO reqVO) {
        // 实例级授权：算出当前账号能看见哪些实例。
        // 注意 inIfPresent 对空集合是「跳过过滤」，等于不过滤 ——
        // 所以空集必须在这里直接返回空页，不能把空集交给 Mapper（否则没授权的人反而看到全部）。
        java.util.Set<Long> visible = instanceGrantService.getAccessibleInstanceIds(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
        if (visible != null && visible.isEmpty()) {
            return PageResult.empty();
        }
        reqVO.setVisibleInstanceIds(visible);
        PageResult<DeviceDO> pageResult = deviceMapper.selectPage(reqVO);
        PageResult<DeviceRespVO> voPage = BeanUtils.toBean(pageResult, DeviceRespVO.class);
        voPage.setList(enrich(pageResult.getList()));
        return voPage;
    }

    @Override
    public java.util.List<cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceSimpleRespVO> getSimpleList(
            String keyword, Integer limit) {
        // 实例级授权必须跟 getDevicePage 一致，否则能通过下拉看到别人的设备
        java.util.Set<Long> visible = instanceGrantService.getAccessibleInstanceIds(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
        // inIfPresent 对空集合是「跳过过滤」，等于不过滤，所以空集必须在这里直接返回
        if (visible != null && visible.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        int capped = (limit == null || limit <= 0) ? 50 : Math.min(limit, 200);

        LambdaQueryWrapperX<DeviceDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.inIfPresent(DeviceDO::getInstanceId, visible);
        if (cn.hutool.core.util.StrUtil.isNotBlank(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(DeviceDO::getFriendlyName, kw)
                    .or().like(DeviceDO::getEntityId, kw));
        }
        // capped 是 int，拼进 SQL 无注入风险；LIMIT 不能走参数绑定，只能拼字面量
        wrapper.orderByAsc(DeviceDO::getId).last("LIMIT " + capped);

        return BeanUtils.toBean(deviceMapper.selectList(wrapper),
                cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DeviceSimpleRespVO.class);
    }

    @Override
    public DeviceRespVO getDevice(Long id) {
        DeviceDO device = deviceMapper.selectById(id);
        if (device == null) {
            throw exception(DEVICE_NOT_EXISTS);
        }
        // 列表已经过滤了实例授权，单条详情也必须过滤：
        // 否则按 id 猜一个编号就能读到别人实例下设备的全部信息
        validateInstanceAccessible(device.getInstanceId());
        return enrich(List.of(device)).get(0);
    }

    /**
     * 每个域允许调用的服务（白名单）
     *
     * 为什么不做「服务名透传」：HA 的服务空间非常大（含自动化、脚本、模板），
     * 透传等于把整个 HA 暴露给前端。一个拼错的服务名轻则 400，
     * 重则触发用户自己写的自动化。这里只放「控制设备本身」的服务。
     */
    private static final Map<String, Set<String>> ALLOWED_SERVICES = Map.of(
            "light", Set.of("turn_on", "turn_off", "toggle"),
            "switch", Set.of("turn_on", "turn_off", "toggle"),
            "fan", Set.of("turn_on", "turn_off", "toggle", "set_percentage"),
            "cover", Set.of("open_cover", "close_cover", "stop_cover", "set_cover_position", "toggle"),
            "climate", Set.of("turn_on", "turn_off", "set_temperature", "set_hvac_mode", "set_fan_mode"),
            "lock", Set.of("lock", "unlock", "open"),
            "vacuum", Set.of("start", "pause", "stop", "return_to_base", "locate"),
            "media_player", Set.of("media_play", "media_pause", "media_stop", "volume_set", "volume_mute")
            // sensor / binary_sensor 是只读的，不在表里 → 天然不可控
    );

    /** 参数取值范围，越界直接拦在本地，不发请求给 HA */
    private static final Map<String, int[]> PARAM_RANGES = Map.of(
            "brightness", new int[]{0, 255},
            "brightness_pct", new int[]{0, 100},
            "color_temp_kelvin", new int[]{2000, 6500},
            "position", new int[]{0, 100},
            "percentage", new int[]{0, 100},
            "temperature", new int[]{5, 35},
            "volume_level", new int[]{0, 100}
    );

    @Override
    public DeviceControlRespVO controlDevice(DeviceControlReqVO reqVO) {
        return controlDevice(reqVO, false);
    }

    @Override
    public DeviceControlRespVO controlDevice(DeviceControlReqVO reqVO, boolean skipGrant) {
        DeviceDO device = deviceMapper.selectById(reqVO.getDeviceId());
        if (device == null) {
            throw exception(DEVICE_NOT_EXISTS);
        }
        String domain = device.getDomain();
        Set<String> allowed = ALLOWED_SERVICES.get(domain);
        if (allowed == null) {
            throw exception(DEVICE_CONTROL_NOT_SUPPORTED, domain);
        }
        if (!allowed.contains(reqVO.getService())) {
            throw exception(DEVICE_CONTROL_SERVICE_INVALID, domain, reqVO.getService());
        }
        /*
         * 能看见 ≠ 能动手：只读级别的账号不许下发控制。
         *
         * 分享页走 skipGrant=true 跳过这一步 —— 那里没有登录用户，
         * 授权已经由「分享 token + 该点位属于这个方案 + 这条分享允许操作设备」三重校验承担，
         * 不跳的话客户在自己家点开关会收到「只有查看权限」，功能等于废掉。
         */
        if (!skipGrant && !instanceGrantService.canControl(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId(),
                device.getInstanceId())) {
            throw exception(GRANT_NO_CONTROL);
        }
        Map<String, Object> data = reqVO.getData() == null ? Map.of() : reqVO.getData();
        validateControlParams(domain, reqVO.getService(), data);

        // 取实例连接信息
        HaEndpoint endpoint;
        try {
            endpoint = haEndpointResolvers.get(0).resolve(device.getInstanceId());
        } catch (RuntimeException e) {
            log.warn("[controlDevice][设备({}) 的实例({}) 连接信息不可用]", device.getId(), device.getInstanceId(), e);
            throw exception(DEVICE_CONTROL_NO_ENDPOINT, device.getInstanceId());
        }

        JsonNode dataNode = JsonUtils.convertObject(data, JsonNode.class);
        HaServiceClient.HaCallResult result = haServiceClient.callService(
                endpoint, domain, reqVO.getService(), device.getEntityId(), dataNode, 15_000);

        DeviceControlRespVO resp = new DeviceControlRespVO();
        resp.setSuccess(result.isSuccess());
        resp.setHttpStatus(result.getHttpStatus());
        if (!result.isSuccess()) {
            resp.setMessage(result.getError());
            return resp;
        }
        /*
         * 先把库里的状态读出来 —— 虚拟实例（virtual://）在这一步的值就是执行结果，
         * 因为它不经过 HTTP，状态是刚才直接写进库的。
         *
         * 顺序很关键：原来是「先 refreshState 再 selectById」，两个动作在同一个 try 里。
         * 虚拟实例没有 HA 可回读，refreshState 一抛异常，后面的 selectById 就不执行了 ——
         * 结果响应里的 state 是空的，界面显示「已下发但不知道现在什么状态」。
         */
        DeviceDO afterCall = deviceMapper.selectById(device.getId());
        if (afterCall != null) {
            resp.setState(afterCall.getState());
        }
        // 真实 HA 再回读一次覆盖：卡片上的显示要立刻跟上，
        // 不能让用户点完灯还显示「关」，等下次手动刷新才变。
        try {
            refreshState(device.getInstanceId(), device.getEntityId());
            DeviceDO refreshed = deviceMapper.selectById(device.getId());
            if (refreshed != null) {
                resp.setState(refreshed.getState());
            }
        } catch (RuntimeException e) {
            // 回读失败不影响控制结果，虚拟实例就会走到这里（没有 HA 可回读）
            log.debug("[controlDevice][设备({}) 回读状态失败]", device.getId(), e);
        }
        /*
         * 回读到的状态还是 unavailable，说明这条指令没有落地。
         *
         * HA 对「实体不存在」「实体离线」都回 HTTP 200 —— 只按 httpStatus 判成功会「假装成功」：
         * 用户点了开关，界面提示操作成功，设备其实一动没动。这比直接报错更坏，
         * 因为用户会以为家里灯已经开了。
         *
         * 只在回读成功、且状态确实是 unavailable 时才这么判；
         * 虚拟实例没有 HA 可回读（走 catch 分支），状态是执行结果，不会被误判。
         */
        if ("unavailable".equals(resp.getState())) {
            resp.setSuccess(false);
            resp.setMessage("设备当前离线（HA 状态 unavailable），指令未下发。"
                    + "请检查设备供电、网关连接或网络后重试。");
        }
        return resp;
    }

    /** 参数越界在本地拦掉，别让 HA 返回一个看不懂的 400 */
    private void validateControlParams(String domain, String service, Map<String, Object> data) {
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            int[] range = PARAM_RANGES.get(entry.getKey());
            if (range == null || !(entry.getValue() instanceof Number num)) {
                continue;
            }
            double v = num.doubleValue();
            if (v < range[0] || v > range[1]) {
                throw exception(DEVICE_CONTROL_PARAM_OUT_OF_RANGE,
                        entry.getKey(), String.valueOf(range[0]), String.valueOf(range[1]));
            }
        }
    }

    @Override
    public DeviceStatisticsRespVO getStatistics() {
        // 统计也必须按实例授权过滤，否则被限制到 1 个实例的账号
        // 在页头看到的是全租户几千台设备的 KPI，和他的列表对不上，还顺带泄露了别人的规模
        java.util.Set<Long> visible = instanceGrantService.getAccessibleInstanceIds(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
        if (visible != null && visible.isEmpty()) {
            // 空集直接返回全 0：不能把空集合丢给 SQL（IN () 非法），
            // 也不能靠 inIfPresent（它对空集是「跳过过滤」，反而看到全部）
            DeviceStatisticsRespVO empty = new DeviceStatisticsRespVO();
            empty.setDomainCounts(new ArrayList<>());
            empty.setTotal(0L);
            empty.setLinkedCount(0L);
            empty.setUnlinkedCount(0L);
            return empty;
        }

        DeviceStatisticsRespVO resp = new DeviceStatisticsRespVO();
        List<Map<String, Object>> rows = deviceMapper.selectDomainCountList(visible);
        List<DeviceStatisticsRespVO.DomainCount> domainCounts = new ArrayList<>(rows.size());
        long total = 0L;
        for (Map<String, Object> row : rows) {
            String domain = asString(pickIgnoreCase(row, "domain"));
            long count = asLong(pickIgnoreCase(row, "cnt"));
            if (domain == null) {
                continue;
            }
            domainCounts.add(new DeviceStatisticsRespVO.DomainCount(domain, count));
            total += count;
        }
        domainCounts.sort((a, b) -> Long.compare(b.getCount(), a.getCount()));
        resp.setDomainCounts(domainCounts);
        resp.setTotal(total);
        resp.setLinkedCount(deviceMapper.selectCountByProductIdPresent(true, visible));
        resp.setUnlinkedCount(deviceMapper.selectCountByProductIdPresent(false, visible));
        return resp;
    }

    // ==================== 修改 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDevice(DeviceUpdateReqVO reqVO) {
        DeviceDO device = deviceMapper.selectById(reqVO.getId());
        if (device == null) {
            throw exception(DEVICE_NOT_EXISTS);
        }
        // 设备所属实例不在授权范围内就不许改：否则能按 id 改别人实例设备的
        // 产品关联 / 项目 / 房间，改完对方的统计口径就全乱了
        validateInstanceAccessible(device.getInstanceId());
        // 关联产品必须是产品库里真实存在的，否则后面按产品统计设备台数会莫名多出来
        if (reqVO.getProductId() != null && productMapper.selectById(reqVO.getProductId()) == null) {
            throw exception(PRODUCT_NOT_EXISTS);
        }

        // 两类字段用两种写法，原因是「能不能清空」不一样：
        //   friendlyName / remark：实体更新（null 跳过，不会被误清）
        //   productId / projectId / roomName：wrapper.set 显式赋值，传 null 就是解绑
        // 这里绝不能把整个 DO 拷过去更新 —— 会把 state / entityId 等 HA 字段一起写坏，
        // 也违反了「同步与手工修改互不覆盖」的约定。
        DeviceDO updateObj = new DeviceDO();
        updateObj.setFriendlyName(reqVO.getFriendlyName());
        updateObj.setRemark(reqVO.getRemark());
        LambdaUpdateWrapper<DeviceDO> wrapper = new LambdaUpdateWrapper<DeviceDO>()
                .eq(DeviceDO::getId, reqVO.getId())
                .set(DeviceDO::getProductId, reqVO.getProductId())
                .set(DeviceDO::getProjectId, reqVO.getProjectId())
                .set(DeviceDO::getRoomName, reqVO.getRoomName());
        deviceMapper.update(updateObj, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchBind(DeviceBindReqVO reqVO) {
        if (reqVO.getDeviceIds() == null || reqVO.getDeviceIds().isEmpty()) {
            throw exception(DEVICE_BATCH_BIND_EMPTY);
        }
        List<Long> deviceIds = reqVO.getDeviceIds().stream().filter(Objects::nonNull).distinct().toList();
        if (deviceIds.isEmpty()) {
            throw exception(DEVICE_BATCH_BIND_EMPTY);
        }
        // 批量改设备会跨实例：先查出这批设备真实归属的实例集合，逐个校验。
        // 任何一个实例不在授权范围内就整批拒绝 —— 不做部分成功，
        // 否则用户在页面上看到「已关联 200 台」，实际只改了其中 3 台，没人能对上账。
        List<DeviceDO> targets = deviceMapper.selectBatchIds(deviceIds);
        Set<Long> instanceIds = targets.stream().map(DeviceDO::getInstanceId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        for (Long instanceId : instanceIds) {
            validateInstanceAccessible(instanceId);
        }
        // 一条 UPDATE 搞定，不做逐条更新：一次勾 200 台设备时差别是 1 次 SQL 对 200 次
        int rows = deviceMapper.updateBind(deviceIds, reqVO.getProjectId(),
                truncate(reqVO.getRoomName(), 64));
        log.info("[batchBind] 批量关联 {} 台设备到项目 {}（房间 {}），实际更新 {} 行",
                deviceIds.size(), reqVO.getProjectId(), reqVO.getRoomName(), rows);
    }

    // ==================== 列表填充 ====================

    @Override
    public Map<Long, String> getProductNameMap(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        List<ProductDO> products = productMapper.selectList(ProductDO::getId, productIds);
        return products.stream()
                .filter(p -> p.getName() != null)
                .collect(Collectors.toMap(ProductDO::getId, ProductDO::getName, (a, b) -> a));
    }

    @Override
    public Map<Long, String> getProjectNameMap(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Map.of();
        }
        List<ProjectDO> projects = projectMapper.selectList(ProjectDO::getId, projectIds);
        return projects.stream()
                .filter(p -> p.getName() != null)
                .collect(Collectors.toMap(ProjectDO::getId, ProjectDO::getName, (a, b) -> a));
    }

    @Override
    public Map<Long, String> getInstanceNameMap(Collection<Long> instanceIds) {
        if (instanceIds == null || instanceIds.isEmpty()) {
            return Map.of();
        }
        // 实例是「十几个以内」的小表，直接全量取再在内存里挑，
        // 比按 ids 拼 in 查询更省事，也省掉一个只为填充服务的 mapper 方法
        List<HaInstanceRespVO> instances = haInstanceService.getInstanceSimpleList();
        Map<Long, String> result = new HashMap<>(instances.size());
        instances.forEach(i -> {
            if (i.getId() != null && instanceIds.contains(i.getId())) {
                result.put(i.getId(), i.getName());
            }
        });
        return result;
    }

    /**
     * 填充产品名与实例名
     *
     * 两次 IN 查询解决，不在循环里查库：列表 20 行如果逐行查产品名，就是 40 次额外 SELECT。
     */
    private List<DeviceRespVO> enrich(List<DeviceDO> devices) {
        List<DeviceRespVO> list = BeanUtils.toBean(devices, DeviceRespVO.class);
        if (list.isEmpty()) {
            return list;
        }
        Set<Long> productIds = list.stream().map(DeviceRespVO::getProductId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> projectIds = list.stream().map(DeviceRespVO::getProjectId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> instanceIds = list.stream().map(DeviceRespVO::getInstanceId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> productNames = getProductNameMap(productIds);
        Map<Long, String> projectNames = getProjectNameMap(projectIds);
        Map<Long, String> instanceNames = getInstanceNameMap(instanceIds);
        list.forEach(vo -> {
            vo.setProductName(vo.getProductId() == null ? null : productNames.get(vo.getProductId()));
            vo.setProjectName(vo.getProjectId() == null ? null : projectNames.get(vo.getProjectId()));
            vo.setInstanceName(vo.getInstanceId() == null ? null : instanceNames.get(vo.getInstanceId()));
        });
        return list;
    }

    // ==================== HA 交互 ====================

    /**
     * 拉全部实体状态
     *
     * GET {baseUrl}/api/states → 数组，一条一个实体：
     *   {"entity_id":"light.x","state":"on","attributes":{...},"last_changed":"...","last_updated":"..."}
     *
     * 注意：这里拿不到所属区域（area）和厂商/型号，那些在 HA 的注册表接口里，
     * 需要 WebSocket 或 /api/template 才能取到，成本和收益不划算，先留空让用户手工填。
     */
    private List<JSONObject> fetchStateList(HaInstanceDO instance) {
        // 服务端发起的请求一律走 effectiveUrl：frp 实例的 baseUrl 是门店内网，服务端拨不到
        String url = joinUrl(instance.effectiveUrl(), "/api/states");
        HttpResponse response = sendGet(url, instance.getAccessToken());
        try {
            String body = handleResponse(response, url, null);
            JSONArray array;
            try {
                array = JSONUtil.parseArray(body);
            } catch (Exception e) {
                // 地址填成了路由器管理页之类的场景：HTTP 200 但返回的是 HTML
                throw exception(DEVICE_SYNC_FAILED, "HA 返回的不是合法的实体列表，请确认地址是 Home Assistant");
            }
            List<JSONObject> result = new ArrayList<>(array.size());
            for (Object o : array) {
                if (o instanceof JSONObject obj) {
                    result.add(obj);
                }
            }
            return result;
        } finally {
            response.close();
        }
    }

    /** 拉单个实体状态：GET {effectiveUrl}/api/states/{entityId} */
    private JSONObject fetchSingleState(HaInstanceDO instance, String entityId) {
        String url = joinUrl(instance.effectiveUrl(), "/api/states/" + entityId);
        HttpResponse response = sendGet(url, instance.getAccessToken());
        try {
            String body = handleResponse(response, url, entityId);
            try {
                return JSONUtil.parseObj(body);
            } catch (Exception e) {
                throw exception(DEVICE_SYNC_FAILED, "HA 返回的不是合法的实体状态，请确认地址是 Home Assistant");
            }
        } finally {
            response.close();
        }
    }

    /**
     * 发一个带 Bearer 的 GET
     *
     * 只在这里捕获「连不上」：地址错、端口没开、内网不通、超时都会抛 RuntimeException
     * （hutool 的 IORuntimeException / HttpException 都属于这一类）。
     * 响应状态码的判断放在调用方，避免把自己抛的业务异常又包一层「无法连接」。
     */
    /**
     * 批量取「实体 → 区域名」
     *
     * 为什么用 /api/template 而不是 WebSocket：
     *   REST /api/states 的 attributes 里没有 area（只有 WebSocket 的 entity registry 才有）。
     *   但 HA 的 template 引擎暴露了 area_name() 函数，一次 POST 就能把所有实体算完，
     *   比开 WebSocket、维护长连接、处理重连简单得多。
     *
     * 为什么失败不抛异常：拿不到区域只影响「位置」这一列显示，设备该同步还得同步。
     * 本机实测 token 失效时这里返回 401，主流程必须照常继续。
     */
    private Map<String, String> fetchAreaMap(HaInstanceDO instance) {
        Map<String, String> map = new HashMap<>();
        try {
            String url = joinUrl(instance.effectiveUrl(), "/api/template");
            // 模板里不要换行，避免 JSON 转义踩坑
            String tpl = "{% set ns = namespace(items=[]) %}"
                    + "{% for s in states %}"
                    + "{% set a = area_name(s.entity_id) %}"
                    + "{% if a %}{% set ns.items = ns.items + [s.entity_id + '|' + a] %}{% endif %}"
                    + "{% endfor %}{{ ns.items | join('\n') }}";
            String body = "{\"template\":\"" + tpl.replace("\"", "\\\"") + "\"}";
            HttpResponse response = sendPostJson(url, instance.getAccessToken(), body);
            String text = handleResponse(response, url, null);
            if (!StringUtils.hasText(text)) return map;
            for (String line : text.split("\n")) {
                int idx = line.indexOf('|');
                if (idx <= 0) continue;
                map.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
            }
            log.debug("[fetchAreaMap] 实例 {} 取到 {} 个区域映射", instance.getId(), map.size());
        } catch (Exception e) {
            // 401 / 超时 / 模板语法不支持（老版本 HA）都在这里兜住
            log.warn("[fetchAreaMap] 实例 {} 取区域失败，本次位置留空：{}", instance.getId(), e.getMessage());
        }
        return map;
    }

    /** POST JSON：与 sendGet 同一套 hutool 客户端，超时和 Accept-Encoding 保持一致 */
    private HttpResponse sendPostJson(String url, String token, String jsonBody) {
        return HttpRequest.post(url)
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .header("Accept-Encoding", "identity")
                .timeout(HA_HTTP_TIMEOUT_MS)
                .body(jsonBody)
                .execute();
    }

    private HttpResponse sendGet(String url, String token) {
        try {
            return HttpRequest.get(url)
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    // 显式要明文，不要 gzip。
                    // HA 的 /api/states 在 973 个实体时压完 58KB、解压后 426KB，
                    // hutool 解这份响应会抛 ZipException: invalid stored block（真实踩过）。
                    // 内网传输 400KB 无所谓，换来的是「一定读得到」。
                    .header("Accept-Encoding", "identity")
                    .timeout(HA_HTTP_TIMEOUT_MS)
                    .execute();
        } catch (HttpException e) {
            throw exception(DEVICE_SYNC_FAILED, "无法连接 " + url + "：" + e.getMessage());
        } catch (RuntimeException e) {
            throw exception(DEVICE_SYNC_FAILED, "无法连接 " + url + "：" + e.getMessage());
        }
    }

    /**
     * 校验 HTTP 状态码并返回响应体
     *
     * @param entityId 非空表示这是单实体请求，404 时按「实体不存在」报错
     */
    private String handleResponse(HttpResponse response, String url, String entityId) {
        int status = response.getStatus();
        if (status == 404 && entityId != null) {
            throw exception(DEVICE_ENTITY_NOT_FOUND, entityId);
        }
        if (status == 401 || status == 403) {
            throw exception(DEVICE_SYNC_FAILED, "令牌被拒绝（HTTP " + status + "），请到 HA 里重新生成长期访问令牌");
        }
        if (status < 200 || status >= 300) {
            throw exception(DEVICE_SYNC_FAILED, "HA 返回 HTTP " + status + "（" + url + "）");
        }
        String body = response.body();
        if (!StringUtils.hasText(body)) {
            throw exception(DEVICE_SYNC_FAILED, "HA 返回了空响应（" + url + "）");
        }
        return body;
    }

    // ==================== 私有工具 ====================

    /**
     * 取实例并校验令牌
     *
     * 存在性校验交给 iot-instance 的 validateInstanceExists（它抛 INSTANCE_NOT_EXISTS），
     * 这里只补一条设备模块关心的检查：没令牌就不用往下走了，省一次必然 401 的请求，
     * 也避免在用户的 HA 里刷一堆登录失败记录。
     */
    private HaInstanceDO getInstanceRequired(Long instanceId) {
        // 没传实例是「用户没选」，和「选了但不存在」是两种错误，提示要给对
        if (instanceId == null) {
            throw exception(DEVICE_INSTANCE_REQUIRED);
        }
        HaInstanceDO instance = haInstanceService.validateInstanceExists(instanceId);
        // 虚拟实例（virtual://）不依赖真实 HA 令牌与地址；调用方会在令牌校验前先识别并早退，
        // 这里放行虚拟实例，避免「同步设备 / 刷新状态」被误报为未配置令牌
        if (haVirtualDeviceService.isVirtual(instance.effectiveUrl())) {
            return instance;
        }
        if (!StringUtils.hasText(instance.getAccessToken())) {
            throw exception(DEVICE_TOKEN_MISSING);
        }
        // 判空用 effectiveUrl：frp 实例只有 access_url 有值、base_url 也可能还没填，
        // 用 getBaseUrl 判空会误报「实例地址为空」
        if (!StringUtils.hasText(instance.effectiveUrl())) {
            throw exception(DEVICE_SYNC_FAILED, "实例地址为空，请先到「HA 实例」里配置地址");
        }
        return instance;
    }

    /**
     * 实例级授权校验：当前账号看不见这个实例就直接拒绝
     *
     * 语义交给 InstanceGrantService.canAccess 统一处理（三态）：
     *   null（超管 / 从没配过授权）= 放行；空集 = 全拒；集合 = 只看 contains。
     * 这里刻意不自己写 visible.contains(...)—— 那会漏掉 null 分支，
     * 一配授权就把超管锁在门外。
     */
    private void validateInstanceAccessible(Long instanceId) {
        if (!instanceGrantService.canAccess(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId(),
                instanceId)) {
            throw exception(GRANT_NO_ACCESS);
        }
    }

    /**
     * 把 HA 返回的一条状态写进 DO（只写 HA 侧字段）
     *
     * @param forInsert 新增时为 true：此时才写 friendlyName / deviceClass 等「初始化字段」
     */
    private void applyHaFields(DeviceDO device, JSONObject item, JSONObject attributes,
                               LocalDateTime now, boolean forInsert) {
        String state = item.getStr("state");
        device.setState(truncate(state, 64));
        device.setAvailable(!HA_STATE_UNAVAILABLE.equals(state));
        device.setLastChanged(parseHaTime(item.getStr("last_changed")));
        device.setLastSynced(now);
        if (attributes != null) {
            device.setAttributes(JSONUtil.toJsonStr(attributes));
            if (forInsert) {
                device.setDeviceClass(truncate(attributes.getStr("device_class"), 64));
            }
            // 厂商/型号：部分集成会放在 attributes 里，有就顺手带上，没有就留空（states 接口不保证有）
            if (forInsert) {
                device.setManufacturer(truncate(attributes.getStr("manufacturer"), 64));
                device.setModel(truncate(attributes.getStr("model"), 64));
            }
        } else {
            device.setAttributes("{}");
        }
    }

    /**
     * HA 里已经不存在的实体 → 标为不可用（不删行）
     *
     * 只更新 available 这一列，用批量 update 而不是逐条，逻辑同同步主流程。
     */
    private int markMissingOffline(Map<String, DeviceDO> existMap, Set<String> haEntityIds) {
        List<DeviceDO> offlineList = new ArrayList<>();
        for (Map.Entry<String, DeviceDO> entry : existMap.entrySet()) {
            DeviceDO device = entry.getValue();
            if (haEntityIds.contains(entry.getKey())) {
                continue;
            }
            if (Boolean.FALSE.equals(device.getAvailable())) {
                continue; // 已经标过了，不重复写
            }
            DeviceDO update = new DeviceDO();
            update.setId(device.getId());
            update.setAvailable(false);
            update.setLastSynced(LocalDateTime.now());
            offlineList.add(update);
        }
        if (offlineList.isEmpty()) {
            return 0;
        }
        deviceMapper.updateBatch(offlineList, BATCH_SIZE);
        return offlineList.size();
    }

    /** entityId 的前缀就是域：light.a_b → light */
    private String resolveDomain(String entityId) {
        int idx = entityId.indexOf('.');
        return idx > 0 ? entityId.substring(0, idx) : entityId;
    }

    /**
     * sensor 域里哪些才算「真实设备」
     *
     * HA 的 sensor 是个大杂烩：除了温湿度、功率、电量这些真实测量，
     * 还塞满了 backup 状态、下次日出时间、集成版本号这类**元数据**。
     * 它们在设备列表里毫无意义，还会把列表冲得没法看（实测 193 个 sensor 里
     * 有一批就是这种）。
     *
     * 判断依据完全是照着真实数据定的：
     *   1. device_class = timestamp / enum → 元数据（备份状态、下次触发时间）
     *   2. entity_id 命中 backup / sun_ / _next_ / _last_ → HA 自己的运行信息
     *   3. 其余一律保留
     *
     * 为什么第 3 条是「保留」而不是继续按关键词筛：
     *   各家集成的命名毫无规律（不同厂商、ESPHome 各不相同），
     *   关键词黑名单迟早误杀真实传感器。宁可多留几个让用户在界面上手动忽略，
     *   也不要让「客厅温湿度」这种关键设备悄悄消失。
     *
     * 另外记一笔：REST API 的 /api/states **不返回 entity_category**，
     * 所以没法用官方的「诊断类」标记来过滤（那要读 WebSocket 的 entity registry）。
     * 我实测 193 个 sensor 里带 entity_category 的是 0 个。
     */
    private boolean isMeaningfulSensor(String entityId, JSONObject attributes) {
        if (attributes != null) {
            String deviceClass = attributes.getStr("device_class");
            if ("timestamp".equals(deviceClass) || "enum".equals(deviceClass)) {
                return false;
            }
        }
        String lower = entityId.toLowerCase();
        return !(lower.contains("backup") || lower.contains("sun_")
                || lower.contains("_next_") || lower.contains("_last_"));
    }

    /**
     * 解析 HA 的时间：yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX
     *
     * 带时区偏移，不能直接 LocalDateTime.parse（会抛异常）。
     * 转成本机时区再存，列表页展示时不用前端再算。
     */
    private LocalDateTime parseHaTime(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            return OffsetDateTime.parse(text).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (DateTimeParseException e) {
            // 极少数集成会给出不带偏移的时间，走到这里就丢掉，不要让整批同步失败
            log.debug("[parseHaTime] 无法解析时间：{}", text);
            return null;
        }
    }

    /** 拼接 URL，避免 baseUrl 末尾斜杠导致 //api/states */
    private String joinUrl(String baseUrl, String path) {
        String base = baseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + path;
    }

    /** 截断超长字符串：HA 的 state 可能很长，而列宽有限，宁可截断也要保证整批写入成功 */
    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private Object pickIgnoreCase(Map<String, Object> row, String key) {
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (key.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private String asString(Object value) {
        return value == null ? null : value.toString();
    }

    private long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
