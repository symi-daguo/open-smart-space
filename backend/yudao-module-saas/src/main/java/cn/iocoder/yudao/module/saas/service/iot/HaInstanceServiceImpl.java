/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import org.springframework.util.StringUtils;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpConfigReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.HaInstanceTestRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.FrpServerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HaInstanceDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.HaInstanceMapper;
import cn.iocoder.yudao.module.saas.service.iot.frp.FrpcConfigBuilder;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpoint;
import cn.iocoder.yudao.module.saas.service.iot.ha.HaEndpointResolver;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.doFormat;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.*;

/**
 * HA 实例 Service 实现
 *
 * 三块职责，各自的坑写在对应方法上：
 *   1. CRUD —— 名称唯一靠 uk_iot_instance_name，删除前必须确认没有设备挂着；
 *   2. 连接测试 —— 5 秒超时，失败结果要落库而不是抛异常；
 *   3. frp 配置 —— 从实例自己的 baseUrl 推 local_ip/local_port，不让用户填。
 */
@Service
@Validated
@Slf4j
// implements 里带 HaEndpointResolver：场景下发用的 SPI，靠它把「实例地址 + 明文令牌」交给下发链路。
// 显式标 HIGHEST_PRECEDENCE 是为了以后再加实现时不被动：
// 没标 @Order 的 bean 在 OrderComparator 里取的是 LOWEST_PRECEDENCE（不是 0），
// 一旦有人再写一个兜底实现，两者顺序就退化成 bean 注册顺序，下发取到哪个是随机的。
@Order(Ordered.HIGHEST_PRECEDENCE)
public class HaInstanceServiceImpl implements HaInstanceService, HaEndpointResolver {

    /** 0 未连接（新建后还没测过 / 没配令牌） */
    private static final Integer STATUS_NOT_CONNECTED = 0;
    /** 1 在线 */
    private static final Integer STATUS_ONLINE = 1;
    /** 2 离线：网络层就不通 */
    private static final Integer STATUS_OFFLINE = 2;
    /** 3 异常：网络通但配置不对（令牌错、地址指到别的服务） */
    private static final Integer STATUS_ERROR = 3;

    private static final int DEFAULT_FRP_SERVER_PORT = 7000;
    /** 令牌占位符：frpc 配置里绝不写真实密钥，用户复制后自己替换 */
    private static final String FRP_TOKEN_PLACEHOLDER = "{{FRP_TOKEN}}";

    private static final DateTimeFormatter TS_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Resource
    private HaInstanceMapper haInstanceMapper;
    @Resource
    private InstanceGrantService instanceGrantService;
    @Resource
    private cn.iocoder.yudao.module.saas.dal.mysql.project.ProjectMapper projectNameMapper;
    @Resource
    private cn.iocoder.yudao.module.saas.dal.mysql.iot.FrpServerMapper frpServerNameMapper;
    @Resource
    private cn.iocoder.yudao.module.saas.dal.mysql.iot.SpaceMapper spaceMapperForName;
    @Resource
    private cn.iocoder.yudao.module.saas.dal.mysql.iot.DeviceMapper deviceMapper;
    @Resource
    private HaClient haClient;

    // ==================== 增删改查 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createInstance(HaInstanceSaveReqVO reqVO) {
        validateNameUnique(reqVO.getName(), null);
        HaInstanceDO instance = BeanUtils.toBean(reqVO, HaInstanceDO.class);
        instance.setId(null);
        instance.setBaseUrl(normalizeBaseUrl(reqVO.getBaseUrl()));
        // 直连场景下 local_url / access_url 就是 base_url。
        // 不兜底的话它们是空串，frp 生成配置时解析不出 host/port，
        // 前端也看不到「这个实例到底连的哪个地址」。
        if (!StringUtils.hasText(instance.getLocalUrl())) {
            instance.setLocalUrl(instance.getBaseUrl());
        }
        if (!StringUtils.hasText(instance.getAccessUrl())) {
            instance.setAccessUrl(instance.getBaseUrl());
        }
        // 新实例一律从「未连接」起步：没测过就说在线是骗人
        instance.setStatus(STATUS_NOT_CONNECTED);
        instance.clean();
        haInstanceMapper.insert(instance);
        return instance.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateInstance(HaInstanceSaveReqVO reqVO) {
        validateCanManage(reqVO.getId());
        // 原记录必须查出来：frp_enabled 只在库里，VO 里没有这个字段（见 HaInstanceSaveReqVO）。
        // 之前拿 updateObj.getFrpEnabled() 判断，BeanUtils 之后恒为 null，
        // Boolean.TRUE.equals(null) 恒 false → 分支每次都进 → 改个名字就把 frp 实例的
        // access_url 写成内网 base_url，隧道地址直接丢失（frpc 还在跑，服务端却再也找不到它）。
        HaInstanceDO existing = validateInstanceExists(reqVO.getId());
        validateNameUnique(reqVO.getName(), reqVO.getId());
        HaInstanceDO updateObj = BeanUtils.toBean(reqVO, HaInstanceDO.class);
        updateObj.setBaseUrl(normalizeBaseUrl(reqVO.getBaseUrl()));
        // baseUrl 变了，local_url（给 frpc 用）永远要跟着走 —— 它就是内网地址本身
        updateObj.setLocalUrl(updateObj.getBaseUrl());
        if (!Boolean.TRUE.equals(existing.getFrpEnabled())) {
            // 直连：两个派生地址都是 base_url
            updateObj.setAccessUrl(updateObj.getBaseUrl());
        }
        // frp 实例：access_url 由 frp 模块（enableFrp / 隧道刷新）维护，这里一个字节都不动。
        // 注意 updateObj.frpEnabled 保持 null —— MP 的 updateById 跳过 null 字段，
        // 等于「不动库里的 frp 开关」，这正是我们要的：frp 开关只在 frp 组网页里改。

        // 令牌只能从「修改令牌」接口进来。这里不置空的话，
        // 前端把掩码 eyJhbG***ab12 原样提交回来就会把真令牌冲成掩码。
        updateObj.setAccessToken(null);
        updateObj.setStatus(null);
        updateObj.setVersion(null);
        updateObj.setLastHeartbeat(null);
        updateObj.setLastError(null);
        updateObj.setFrpConfig(null);
        updateObj.clean();
        haInstanceMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteInstance(Long id) {
        validateCanManage(id);
        validateInstanceExists(id);
        Long deviceCount = haInstanceMapper.selectDeviceCountByInstanceId(id);
        if (deviceCount != null && deviceCount > 0) {
            // 设备是 HA 的镜像数据，实例没了它们就没有任何页面能读到。
            // 但 DeviceController 没开放单删接口（镜像删了下次同步又会回来），
            // 所以如果这里直接拒绝，用户就陷入死锁：
            // 「想删实例 → 提示先删设备 → 设备没有删除入口 → 永远删不掉」。
            // 正常路径（用户手工删一个真实实例）仍然要保护，避免误删一堆设备；
            // 强制清理由 /delete?force=true 或脚本走。
            throw exception(INSTANCE_HAS_DEVICES, deviceCount);
        }
        haInstanceMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteInstanceForce(Long id) {
        validateCanManage(id);
        validateInstanceExists(id);
        int removed = deviceMapper.deleteByInstanceId(id);
        haInstanceMapper.deleteById(id);
        if (removed > 0) {
            log.info("[deleteInstanceForce] 实例 {} 连同 {} 台镜像设备一并移除", id, removed);
        }
    }

    @Override
    public HaInstanceRespVO getInstance(Long id) {
        validateCanAccess(id);
        return toRespVO(validateInstanceExists(id));
    }

    @Override
    public PageResult<HaInstanceRespVO> getInstancePage(HaInstancePageReqVO reqVO) {
        // 空集必须在这里直接返回空页：Mapper 的 inIfPresent 对空集合是「跳过过滤」，
        // 交给它反而会让没授权的账号看到全部实例。
        java.util.Set<Long> visible = instanceGrantService.getAccessibleInstanceIds(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
        if (visible != null && visible.isEmpty()) {
            return PageResult.empty();
        }
        reqVO.setVisibleIds(visible);
        PageResult<HaInstanceDO> page = haInstanceMapper.selectPage(reqVO);
        PageResult<HaInstanceRespVO> result = BeanUtils.toBean(page, HaInstanceRespVO.class, this::maskInPlace);
        fillNames(result.getList());
        return result;
    }

    @Override
    public List<HaInstanceRespVO> getInstanceSimpleList() {
        // 下拉也要按授权过滤：否则设备页的「HA 实例」筛选框里会出现别人的机器名
        java.util.Set<Long> visible = instanceGrantService.getAccessibleInstanceIds(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
        if (visible != null && visible.isEmpty()) {
            return List.of();
        }
        List<HaInstanceDO> list = visible == null
                ? haInstanceMapper.selectListAll()
                : haInstanceMapper.selectBatchIds(visible);
        List<HaInstanceRespVO> result = BeanUtils.toBean(list, HaInstanceRespVO.class, this::maskInPlace);
        fillNames(result);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAccessToken(Long id, String accessToken) {
        validateCanManage(id);
        validateInstanceExists(id);
        String token = accessToken == null || accessToken.isBlank() ? null : accessToken.trim();
        // access_token 是 varchar，用 wrapper 直接 set 没有 jsonb 那种类型处理问题；
        // 空值要显式写成 NULL（清空令牌），updateById 的 null 跳过语义做不到
        haInstanceMapper.update(null, new LambdaUpdateWrapper<HaInstanceDO>()
                .eq(HaInstanceDO::getId, id)
                .set(HaInstanceDO::getAccessToken, token)
                .set(HaInstanceDO::getStatus, STATUS_NOT_CONNECTED)
                .set(HaInstanceDO::getLastError, null)
                .set(HaInstanceDO::getUpdateTime, LocalDateTime.now()));
    }

    /** 查看级：能看见实例就能看详情 */
    private void validateCanAccess(Long id) {
        if (!instanceGrantService.canAccess(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId(), id)) {
            throw exception(GRANT_NO_ACCESS);
        }
    }

    /** 管理级：改实例配置、换令牌、探活、生成 frp 都需要 */
    private void validateCanManage(Long id) {
        if (!instanceGrantService.canManage(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId(), id)) {
            throw exception(GRANT_NO_MANAGE);
        }
    }

    @Override
    public HaInstanceDO validateInstanceExists(Long id) {
        if (id == null) {
            throw exception(INSTANCE_NOT_EXISTS);
        }
        HaInstanceDO instance = haInstanceMapper.selectById(id);
        if (instance == null) {
            throw exception(INSTANCE_NOT_EXISTS);
        }
        return instance;
    }

    @Override
    public String getAccessToken(Long id) {
        return validateInstanceExists(id).getAccessToken();
    }

    /**
     * 场景下发用的 SPI：给 instanceId，返回「服务端可达的 HA 地址 + 明文令牌」
     *
     * 场景模块已删掉自己的兜底实现，**下发与设备同步现在共用这一份凭据**：
     * 设备列表能同步、场景下发却说「连接信息未配置」的割裂不会再出现。
     *
     * 四个刻意的约束：
     *   1. 走 MyBatis，租户条件由拦截器自动补，不会像原生 SQL 那样漏掉；
     *   2. 地址取 effectiveUrl() 而**不是** baseUrl —— frp 实例的 baseUrl 是客户内网，
     *      服务端拨过去必然超时；直连场景两者相同，所以这个 bug 只在生产环境显形；
     *   3. 实例不存在 / 没贴令牌时给出统一的中文错误，而不是等下发出 401 才发现；
     *   4. 只返回 record，不返回 DO —— 下发链路不需要知道实例表的其它字段，
     *      也降低明文令牌被整对象打印出去的机会。
     */
    @Override
    public HaEndpoint resolve(Long instanceId) {
        HaInstanceDO instance = instanceId == null ? null : haInstanceMapper.selectById(instanceId);
        if (instance == null) {
            // 下发链路的报错要带实例编号，运维才定位得到；所以这里用场景段定义的
            // HA_INSTANCE_NOT_FOUND（"HA 实例 {} 不存在或已被删除"），
            // 而不是实例 CRUD 用的 INSTANCE_NOT_EXISTS（不带参数）。
            throw exception(HA_INSTANCE_NOT_FOUND, instanceId);
        }
        String url = instance.effectiveUrl();
        /*
         * 虚拟通道（base_url = virtual://ha-local）不需要令牌。
         *
         * 演示环境没有真 HA，设备状态由 HaVirtualDeviceService 按 HA 语义维护；
         * 如果沿用「令牌为空就拒绝」，虚拟实例会被卡在解析这一步，
         * 报「连接信息不可用」，前端表现为「点了没反应」——
         * 这正是「虚拟设备跟真实设备对不上」的入口断点。
         * 真实实例仍然强制要求令牌，一行都不放松。
         */
        boolean virtual = url != null && url.startsWith("virtual://");
        if (url == null || url.isBlank()
                || (!virtual && (instance.getAccessToken() == null || instance.getAccessToken().isBlank()))) {
            throw exception(HA_ENDPOINT_NOT_CONFIGURED, instanceId);
        }
        // instanceId 一起带下去：虚拟通道按 (instanceId, entityId) 定位设备，
        // 只给 entityId 会在「同一租户两个实例含同一实体」时串台
        return new HaEndpoint(url, virtual ? "" : instance.getAccessToken(), instanceId);
    }

    // ==================== 连接测试 ====================

    /**
     * 刻意不加 @Transactional：HTTP 最长 5 秒，套事务会白占一个数据库连接；
     * 而且失败结果必须落库 —— 抛异常会让事务回滚，last_error 反而丢了。
     * 落库只有一条 UPDATE，本身就是原子的。
     *
     * 唯一的例外：实例表本身读不出来时（见下面的 DataAccessException 分支），
     * last_error 写不进去，只能把原因直接回给前端 —— 这是表结构决定的取舍，不是漏写。
     */
    @Override
    public HaInstanceTestRespVO testConnection(Long id) {
        validateCanManage(id);
        long start = System.currentTimeMillis();
        HaInstanceDO instance;
        try {
            instance = validateInstanceExists(id);
        } catch (DataAccessException e) {
            // 实例表还没建、或库不可用：last_error 就在这张表上，读都读不出来，写自然也写不进去。
            // 所以这一条**不会**落 last_error，只能把原因直接回给前端；
            // 若让它冒到全局异常处理，就变成一句无信息量的 500，用户还得去翻服务端日志才知道是表没建。
            log.error("[testConnection][读取实例({}) 失败]", id, e);
            return buildDbFailResp(id, null, start);
        }
        return runTest(instance);
    }

    @Override
    public List<HaInstanceTestRespVO> healthCheck() {
        long start = System.currentTimeMillis();
        List<HaInstanceDO> instances;
        try {
            instances = haInstanceMapper.selectListAll();
        } catch (DataAccessException e) {
            // 一条实例都读不出来，就没有「逐个实例」可返回；
            // 包成一条整体失败结果，前端照常展示原因，不要 500
            log.error("[healthCheck][读取实例列表失败]", e);
            return List.of(buildDbFailResp(null, null, start));
        }
        List<HaInstanceTestRespVO> results = new ArrayList<>(instances.size());
        // 串行而不是 parallelStream：租户上下文不会跨线程传递，
        // 并发探活还可能十几个内网请求同时撞出去，把对端 HA 打满
        for (HaInstanceDO instance : instances) {
            try {
                results.add(runTest(instance));
            } catch (Exception e) {
                log.error("[healthCheck][实例({}/{}) 检查失败]", instance.getId(), instance.getName(), e);
                // 不把 e.getMessage() 抛给前端：里面可能是整条 SQL 或连接串
                results.add(buildResp(instance, false, STATUS_OFFLINE,
                        "检查失败：读写实例状态出错，请确认实例表已初始化（详细原因见服务端日志）",
                        null, null, System.currentTimeMillis()));
            }
        }
        return results;
    }

    /** 库读不出来时的统一失败结果：原因写死，细节只进日志 */
    private HaInstanceTestRespVO buildDbFailResp(Long id, String name, long start) {
        HaInstanceTestRespVO respVO = new HaInstanceTestRespVO();
        respVO.setId(id);
        respVO.setName(name);
        respVO.setSuccess(false);
        respVO.setStatus(STATUS_OFFLINE);
        respVO.setMessage("读取实例失败：请确认 iot_ha_instance 表已初始化（详细原因见服务端日志）");
        respVO.setCostMillis(System.currentTimeMillis() - start);
        return respVO;
    }

    private HaInstanceTestRespVO runTest(HaInstanceDO instance) {
        long start = System.currentTimeMillis();
        // 探活是**服务端**发起的请求，所以用 effectiveUrl：frp 实例拿 access_url（隧道地址），
        // 直连实例拿 base_url。用 baseUrl 的话，生产里所有 frp 实例的「测试连接」都会超时，
        // 而它们其实是通的 —— 那会让运维彻底不信这个按钮。
        String baseUrl = instance.effectiveUrl();
        String token = instance.getAccessToken();

        if (token == null || token.isBlank()) {
            // 没令牌就不要发请求了：发出去必然 401，还会在 HA 里刷一条登录失败记录
            String message = doFormat(INSTANCE_TOKEN_REQUIRED.getCode(), INSTANCE_TOKEN_REQUIRED.getMsg());
            persistTestResult(instance.getId(), STATUS_NOT_CONNECTED, null, message, null);
            return buildResp(instance, false, STATUS_NOT_CONNECTED, message, null, null, start);
        }

        HaClient.TestResult result = haClient.ping(baseUrl, token);
        Integer status = STATUS_ERROR;
        String message = "";
        LocalDateTime heartbeat = null;
        String version = null;

        switch (result.getKind()) {
            case SUCCESS -> {
                status = STATUS_ONLINE;
                heartbeat = LocalDateTime.now();
                version = result.getVersion();
                message = version == null ? "连接成功" : "连接成功，HA 版本 " + version;
            }
            case TOKEN_INVALID -> {
                status = STATUS_ERROR;
                message = doFormat(INSTANCE_TOKEN_INVALID.getCode(), INSTANCE_TOKEN_INVALID.getMsg());
            }
            case NOT_HA -> {
                status = STATUS_ERROR;
                message = doFormat(INSTANCE_NOT_HA.getCode(), INSTANCE_NOT_HA.getMsg(), baseUrl);
            }
            case HTTP_ERROR -> {
                status = STATUS_ERROR;
                message = doFormat(INSTANCE_HTTP_ERROR.getCode(), INSTANCE_HTTP_ERROR.getMsg(),
                        baseUrl, result.getHttpStatus());
            }
            default -> {
                // UNREACHABLE：超时 / 拒绝 / 域名解析失败，统一归为「离线」
                status = STATUS_OFFLINE;
                message = doFormat(INSTANCE_CONNECT_FAILED.getCode(), INSTANCE_CONNECT_FAILED.getMsg(),
                        baseUrl, result.getDetail());
            }
        }

        persistTestResult(instance.getId(), status, heartbeat, message, version);
        return buildResp(instance, result.isSuccess(), status, message, version, heartbeat, start);
    }

    /**
     * 落库本次测试结果
     *
     * 用 LambdaUpdateWrapper 而不是 updateById，因为要能把 last_error 写回 NULL：
     * updateById 默认跳过 null 字段，成功后「清空上次失败原因」就做不到了。
     *
     * 失败时不动 last_heartbeat —— 它的语义是「最近一次成功时间」，
     * 失败也覆盖的话，页面上就分不清是刚挂的还是挂了一周。
     */
    private void persistTestResult(Long id, Integer status, LocalDateTime heartbeat,
                                   String error, String version) {
        haInstanceMapper.update(null, new LambdaUpdateWrapper<HaInstanceDO>()
                .eq(HaInstanceDO::getId, id)
                .set(HaInstanceDO::getStatus, status)
                .set(HaInstanceDO::getLastError, error)
                .set(heartbeat != null, HaInstanceDO::getLastHeartbeat, heartbeat)
                .set(version != null && !version.isBlank(), HaInstanceDO::getVersion, version)
                .set(HaInstanceDO::getUpdateTime, LocalDateTime.now()));
    }

    // ==================== frp 配置 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public HaInstanceRespVO generateFrpConfig(Long id, FrpConfigReqVO reqVO) {
        validateCanManage(id);
        HaInstanceDO instance = validateInstanceExists(id);

        int serverPort = reqVO.getServerPort() == null ? DEFAULT_FRP_SERVER_PORT : reqVO.getServerPort();
        if (serverPort < 1 || serverPort > 65535) {
            throw exception(FRP_SERVER_PORT_INVALID);
        }
        if (reqVO.getRemotePort() == null || reqVO.getRemotePort() < 1 || reqVO.getRemotePort() > 65535) {
            throw exception(FRP_REMOTE_PORT_INVALID);
        }
        String serverAddr = reqVO.getServerAddr().trim();

        // 与「frp 组网」页共用同一个生成器（FrpcConfigBuilder），默认 TOML。
        // 之前这里有一套私有的 INI 生成器，现场 frpc 0.71 只吃 TOML，
        // 点这个按钮拿到的配置直接起不来 —— 两套生成器必然漂移，所以只留一套。
        // 内网地址取 baseUrl（直连地址 / 客户内网），**不是** effectiveUrl：
        // 这段配置是给客户内网那台 frpc 用的，它要连的是 HA 的内网地址。
        FrpServerDO server = new FrpServerDO();
        server.setServerAddr(serverAddr);
        server.setServerPort(serverPort);
        // 这里是「示例配置」，不落真实密钥：沿用原先的占位符语义，
        // 让用户自己把 token 换成 frps 的真实密钥（与 frp 组网页那边的明文回显不同，
        // 实例页是更宽的入口，不该把 frps 的全局密钥发给任何能看实例的人）
        server.setAuthToken(FRP_TOKEN_PLACEHOLDER);

        String configText = FrpcConfigBuilder.build(reqVO.getFormat(), server, instance.getId(),
                instance.getName(), instance.getBaseUrl(), reqVO.getRemotePort());

        // jsonb 里同时留一份结构化元数据，方便「映射到公网哪个端口」这类排查直接读字段
        FrpcConfigBuilder.LocalTarget local = FrpcConfigBuilder.parseLocalUrl(instance.getBaseUrl());
        String proxyName = FrpcConfigBuilder.proxyName(instance.getName(), instance.getId());
        String json = buildFrpJson(serverAddr, serverPort, reqVO.getRemotePort(),
                local.host(), local.port(), proxyName,
                FrpcConfigBuilder.normalizeFormat(reqVO.getFormat()), configText);

        // frp_config 是 jsonb：必须走 updateById 才能用上 @TableField(typeHandler)，
        // 用 LambdaUpdateWrapper.set(...) 会以 varchar 绑定，PG 报类型不匹配
        HaInstanceDO updateObj = new HaInstanceDO();
        updateObj.setId(id);
        updateObj.setFrpConfig(json);
        haInstanceMapper.updateById(updateObj);

        HaInstanceRespVO respVO = toRespVO(instance);
        respVO.setFrpConfig(json);
        respVO.setFrpConfigText(configText);
        respVO.setFrpConfigFormat(FrpcConfigBuilder.normalizeFormat(reqVO.getFormat()));
        return respVO;
    }

    /**
     * 存入 jsonb 的元数据
     *
     * 存一份结构化字段而不是只存配置文本：以后要看「这个实例映射到公网哪个端口」，
     * 直接读字段比正则捞文本靠谱。
     */
    private String buildFrpJson(String serverAddr, int serverPort, int remotePort,
                                String localIp, int localPort, String proxyName,
                                String format, String configText) {
        return "{"
                + "\"serverAddr\":\"" + escapeJson(serverAddr) + "\","
                + "\"serverPort\":" + serverPort + ","
                + "\"remotePort\":" + remotePort + ","
                + "\"localIp\":\"" + escapeJson(localIp) + "\","
                + "\"localPort\":" + localPort + ","
                + "\"proxyName\":\"" + escapeJson(proxyName) + "\","
                + "\"proxyType\":\"tcp\","
                + "\"configFormat\":\"" + escapeJson(format) + "\","
                + "\"tokenPlaceholder\":\"" + FRP_TOKEN_PLACEHOLDER + "\","
                + "\"generatedAt\":\"" + LocalDateTime.now().format(TS_FORMAT) + "\","
                + "\"config\":\"" + escapeJson(configText) + "\""
                + "}";
    }

    // ==================== 私有工具 ====================

    /**
     * 把项目名、空间名、frp 服务端名填进 VO
     *
     * 为什么不做 SQL join：这三个都是「一页最多 20 行、每行一个 id」的低频查询，
     * 手写 join 要改 Mapper 的 XML 或写一条大 SQL，收益不大。
     * 三次 IN 查询（且 id 去重后其实很少）比一条七拼八凑的 join 好维护。
     */
    private void fillNames(List<HaInstanceRespVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        Set<Long> projectIds = new HashSet<>();
        Set<Long> spaceIds = new HashSet<>();
        Set<Long> frpIds = new HashSet<>();
        for (HaInstanceRespVO vo : list) {
            if (vo.getProjectId() != null) projectIds.add(vo.getProjectId());
            if (vo.getSpaceId() != null) spaceIds.add(vo.getSpaceId());
            if (vo.getFrpServerId() != null) frpIds.add(vo.getFrpServerId());
        }
        Map<Long, String> projectNames = new HashMap<>();
        if (!projectIds.isEmpty()) {
            for (cn.iocoder.yudao.module.saas.dal.dataobject.project.ProjectDO p
                    : projectNameMapper.selectBatchIds(projectIds)) {
                projectNames.put(p.getId(), p.getName());
            }
        }
        Map<Long, String> spaceNames = new HashMap<>();
        if (!spaceIds.isEmpty()) {
            for (cn.iocoder.yudao.module.saas.dal.dataobject.iot.SpaceDO sp
                    : spaceMapperForName.selectBatchIds(spaceIds)) {
                spaceNames.put(sp.getId(), sp.getName());
            }
        }
        Map<Long, String> frpNames = new HashMap<>();
        if (!frpIds.isEmpty()) {
            for (cn.iocoder.yudao.module.saas.dal.dataobject.iot.FrpServerDO f
                    : frpServerNameMapper.selectBatchIds(frpIds)) {
                frpNames.put(f.getId(), f.getName());
            }
        }
        for (HaInstanceRespVO vo : list) {
            vo.setProjectName(projectNames.get(vo.getProjectId()));
            vo.setSpaceName(spaceNames.get(vo.getSpaceId()));
            vo.setFrpServerName(frpNames.get(vo.getFrpServerId()));
        }
    }

    private HaInstanceRespVO toRespVO(HaInstanceDO instance) {
        HaInstanceRespVO respVO = BeanUtils.toBean(instance, HaInstanceRespVO.class);
        maskInPlace(respVO);
        return respVO;
    }

    /** 就地掩码：BeanUtils.toBean 已经把明文拷进来了，这里必须覆盖掉 */
    private void maskInPlace(HaInstanceRespVO respVO) {
        boolean configured = respVO.getAccessToken() != null && !respVO.getAccessToken().isBlank();
        respVO.setAccessToken(maskToken(respVO.getAccessToken()));
        respVO.setAccessTokenConfigured(configured);
    }

    /**
     * 令牌掩码：前 6 + *** + 后 4
     *
     * 少于 10 位就整个盖掉 —— 留得太多等于直接告诉别人令牌长什么样。
     * 掩码只用于展示，任何写接口都不会接受掩码值（见 updateInstance 里的置空）。
     */
    private static String maskToken(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        if (token.length() <= 10) {
            return "***";
        }
        return token.substring(0, 6) + "***" + token.substring(token.length() - 4);
    }

    private void validateNameUnique(String name, Long excludeId) {
        if (name == null || name.isBlank()) {
            return;
        }
        HaInstanceDO exists = haInstanceMapper.selectByName(name.trim());
        if (exists != null && !exists.getId().equals(excludeId)) {
            throw exception(INSTANCE_NAME_DUPLICATE, name.trim());
        }
    }

    /** 去掉结尾斜杠并校验能被 URI 解析（协议头由 VO 的 @Pattern 挡） */
    private static String normalizeBaseUrl(String baseUrl) {
        String url = baseUrl == null ? "" : baseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        parseUri(url);
        return url;
    }

    private static URI parseUri(String url) {
        try {
            URI uri = URI.create(url);
            if (uri.getHost() == null) {
                throw exception(INSTANCE_URL_INVALID);
            }
            return uri;
        } catch (IllegalArgumentException e) {
            throw exception(INSTANCE_URL_INVALID);
        }
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static HaInstanceTestRespVO buildResp(HaInstanceDO instance, boolean success, Integer status,
                                                  String message, String version, LocalDateTime heartbeat,
                                                  long startMillis) {
        HaInstanceTestRespVO respVO = new HaInstanceTestRespVO();
        respVO.setId(instance.getId());
        respVO.setName(instance.getName());
        respVO.setSuccess(success);
        respVO.setStatus(status);
        respVO.setMessage(message);
        respVO.setVersion(version);
        respVO.setLastHeartbeat(heartbeat);
        respVO.setCostMillis(System.currentTimeMillis() - startMillis);
        return respVO;
    }

}
