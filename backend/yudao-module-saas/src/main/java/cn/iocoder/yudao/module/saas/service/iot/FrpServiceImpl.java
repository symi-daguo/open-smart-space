/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpConfigRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpPortUsageRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.FrpServerSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.FrpServerDO;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.FrpInstanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.FrpInstanceMapper.InstanceFrpView;
import cn.iocoder.yudao.module.saas.dal.mysql.iot.FrpServerMapper;
import cn.iocoder.yudao.module.saas.service.iot.frp.FrpcConfigBuilder;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.iot.IotErrorCode.*;

/**
 * frp 组网 Service 实现
 *
 * 整体链路：注册 frps → 给实例分配 remote_port → 生成 frpc 配置 → 现场装客户端 → 探活看隧道。
 *
 * 几个贯穿全文件的约定：
 *   1. **端口是稀缺资源**，只在 frp_enabled=true 时占用，停用立即归还（frp_remote_port 置 NULL）；
 *      唯一索引 uk_iot_instance_frp_port 兜住并发抢同一端口的极端情况；
 *   2. **access_url 只由本模块写**：启用时写成 http://{server_addr}:{remote_port}，
 *      停用时退回 local_url。别的模块读它来访问 HA，所以它必须永远是「当前可达的那个地址」；
 *   3. **明文 token 只出现在生成的配置文本里**，接口回的服务端对象一律掩码。
 */
@Service
@Validated
@Slf4j
public class FrpServiceImpl implements FrpService {

    /** iot_frp_server.status：1 启用 */
    private static final Integer SERVER_ENABLED = 1;

    /** 2 隧道在线 */
    private static final Integer FRP_ONLINE = 2;
    /** 3 隧道断开 */
    private static final Integer FRP_OFFLINE = 3;
    /** 4 客户端未启动 —— 目前没有任何路径会自动写入，原因见 refreshStatus 的注释 */
    private static final Integer FRP_CLIENT_DOWN = 4;

    private static final int DEFAULT_SERVER_PORT = 7000;
    private static final int DEFAULT_PORT_START = 20000;
    private static final int DEFAULT_PORT_END = 20999;
    /** 端口池最小容量：小于这个数还不如直接手工指定，说明区间填错了 */
    private static final int MIN_POOL_SIZE = 10;
    private static final int PORT_MIN = 1024;
    private static final int PORT_MAX = 65535;

    /** 探活超时：隧道不通时 frps 会一直 hang 到超时，3 秒足够判断 */
    private static final Duration PROBE_TIMEOUT = Duration.ofSeconds(3);

    /** 探活专用的 HttpClient：只探 access_url，不带任何令牌 */
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(PROBE_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Resource
    private FrpServerMapper frpServerMapper;
    @Resource
    private FrpInstanceMapper frpInstanceMapper;
    @Resource
    private InstanceGrantService instanceGrantService;

    // ==================== 服务端管理 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFrpServer(FrpServerSaveReqVO reqVO) {
        String name = trim(reqVO.getName());
        validateServerNameUnique(name, null);

        int start = reqVO.getRemotePortStart() == null ? DEFAULT_PORT_START : reqVO.getRemotePortStart();
        int end = reqVO.getRemotePortEnd() == null ? DEFAULT_PORT_END : reqVO.getRemotePortEnd();
        validatePortRange(start, end);

        FrpServerDO server = new FrpServerDO();
        server.setName(name);
        server.setServerAddr(normalizeServerAddr(reqVO.getServerAddr()));
        server.setServerPort(reqVO.getServerPort() == null ? DEFAULT_SERVER_PORT : reqVO.getServerPort());
        server.setDashboardPort(reqVO.getDashboardPort());
        server.setAuthToken(blankToNull(reqVO.getAuthToken()));
        server.setVhostHttpPort(reqVO.getVhostHttpPort());
        server.setRemotePortStart(start);
        server.setRemotePortEnd(end);
        server.setStatus(reqVO.getStatus() == null ? SERVER_ENABLED : reqVO.getStatus());
        server.setRemark(reqVO.getRemark());
        frpServerMapper.insert(server);
        return server.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFrpServer(FrpServerSaveReqVO reqVO) {
        FrpServerDO exists = validateServerExists(reqVO.getId());
        String name = trim(reqVO.getName());
        validateServerNameUnique(name, reqVO.getId());

        // 区间校验用「请求值缺省则沿用旧值」后的有效区间：
        // 只改名称的请求不该因为没传端口区间就被判成区间非法
        int start = reqVO.getRemotePortStart() == null ? exists.getRemotePortStart() : reqVO.getRemotePortStart();
        int end = reqVO.getRemotePortEnd() == null ? exists.getRemotePortEnd() : reqVO.getRemotePortEnd();
        validatePortRange(start, end);

        FrpServerDO updateObj = new FrpServerDO();
        updateObj.setId(reqVO.getId());
        updateObj.setName(name);
        updateObj.setServerAddr(normalizeServerAddr(reqVO.getServerAddr()));
        updateObj.setServerPort(reqVO.getServerPort());
        updateObj.setDashboardPort(reqVO.getDashboardPort());
        // 留空 = 不修改：详情接口回的是掩码，原样提交会把真 token 冲成 "abcd12***wxyz"
        updateObj.setAuthToken(blankToNull(reqVO.getAuthToken()));
        updateObj.setVhostHttpPort(reqVO.getVhostHttpPort());
        updateObj.setRemotePortStart(reqVO.getRemotePortStart());
        updateObj.setRemotePortEnd(reqVO.getRemotePortEnd());
        updateObj.setStatus(reqVO.getStatus());
        updateObj.setRemark(reqVO.getRemark());
        frpServerMapper.updateById(updateObj);
    }

    /**
     * 删除服务端
     *
     * 只拦 `frp_enabled = TRUE` 的实例：停用过的实例虽然还留着 frp_server_id（历史线索），
     * 但它已经不占端口、不依赖这台 frps，拿它挡住删除只会让人以为「停用了还删不掉」。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFrpServer(Long id) {
        FrpServerDO server = validateServerExists(id);
        List<InstanceFrpView> inUse = frpInstanceMapper.selectEnabledByServerId(id);
        if (!inUse.isEmpty()) {
            throw exception(FRP_SERVER_IN_USE, server.getName(), inUse.size());
        }
        frpServerMapper.deleteById(id);
    }

    @Override
    public FrpServerRespVO getFrpServer(Long id) {
        return toRespVO(validateServerExists(id));
    }

    @Override
    public PageResult<FrpServerRespVO> getFrpServerPage(FrpServerPageReqVO reqVO) {
        PageResult<FrpServerDO> page = frpServerMapper.selectPage(reqVO);
        return BeanUtils.toBean(page, FrpServerRespVO.class, this::maskInPlace);
    }

    @Override
    public List<FrpServerRespVO> getFrpServerList() {
        List<FrpServerDO> list = frpServerMapper.selectListAll();
        return BeanUtils.toBean(list, FrpServerRespVO.class, this::maskInPlace);
    }

    @Override
    public FrpPortUsageRespVO getPortUsage(Long serverId) {
        FrpServerDO server = validateServerExists(serverId);
        int start = server.getRemotePortStart();
        int end = server.getRemotePortEnd();
        int total = end - start + 1;

        // 区间被改小过的话，历史上分配出去的端口可能落在区间外，这里只统计区间内的，
        // 否则使用率会算出 >100% 这种没人信的数字
        List<Integer> usedPorts = new ArrayList<>();
        for (Integer port : frpInstanceMapper.selectOccupiedPorts(serverId, -1L)) {
            if (port != null && port >= start && port <= end) {
                usedPorts.add(port);
            }
        }

        FrpPortUsageRespVO respVO = new FrpPortUsageRespVO();
        respVO.setServerId(server.getId());
        respVO.setServerName(server.getName());
        respVO.setPortStart(start);
        respVO.setPortEnd(end);
        respVO.setTotalCount(total);
        respVO.setUsedCount(usedPorts.size());
        respVO.setAvailableCount(total - usedPorts.size());
        respVO.setUsageRate(percentage(usedPorts.size(), total));
        respVO.setUsedPorts(usedPorts);
        return respVO;
    }

    @Override
    public Integer allocatePort(Long serverId) {
        FrpServerDO server = validateServerExists(serverId);
        return allocatePort(server, -1L);
    }

    /**
     * 端口分配：区间内取第一个空闲
     *
     * 为什么不是 MAX(remote_port)+1：
     *   删掉中间某个实例后它的端口会被释放（frp_remote_port 置 NULL），MAX+1 看不到这个空洞，
     *   只会一路往上加。跑上一年半载，池子里明明空着几百个位置，MAX 却顶到区间上限，
     *   于是报「端口用尽」—— 运维只能扩区间，而扩区间又要改 frps 防火墙，成本远高于补洞。
     *
     * 复杂度 O(已用端口数 + 区间长度)，区间默认 1000 个，够用；
     * 已用端口用 HashSet 查，不会因为实例多了变慢。
     */
    private Integer allocatePort(FrpServerDO server, Long excludeInstanceId) {
        // 两段「已占用」取并集，缺一段都会撞端口：
        //   ① 同一 frp_server_id 上的（可能来自别的租户，见 selectOccupiedPorts 的 @InterceptorIgnore）；
        //   ② 同一台**物理** frps 上的（server_addr 相同但各租户各建了一条服务端记录的情况）——
        //      这种最隐蔽：两个 frp_server_id 不同，索引 (frp_server_id, remote_port) 拦不住，
        //      但 frps 上的端口是全局的，两家会真的抢同一个端口。
        Set<Integer> used = new HashSet<>(
                frpInstanceMapper.selectOccupiedPorts(server.getId(), excludeInstanceId));
        used.addAll(frpInstanceMapper.selectOccupiedPortsByServerAddr(
                server.getServerAddr(), excludeInstanceId));
        int start = server.getRemotePortStart();
        int end = server.getRemotePortEnd();
        for (int port = start; port <= end; port++) {
            if (!used.contains(port)) {
                return port;
            }
        }
        // 报错要带上服务端名和区间：用户看到「用尽」的第一反应是「扩哪儿」，不给区间等于没说
        throw exception(FRP_PORT_POOL_EXHAUSTED, server.getName(), start, end);
    }

    // ==================== 实例隧道 ====================

    /**
     * 启用隧道
     *
     * 顺序是刻意的：先校验项目归属（没有项目，映射出来的地址没人认得是哪个店），
     * 再校验服务端可用，最后才动库 —— 任何一步失败都不应该先把旧端口释放掉。
     *
     * 「先释放旧端口再重新分配」这里用 excludeInstanceId 等效实现：
     * 查占用时把自己的旧端口排除，分配时它自然重新变成候选，省掉一次 UPDATE 和一次 rt。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public FrpConfigRespVO enableFrp(Long instanceId, Long serverId) {
        validateCanManage(instanceId);
        InstanceFrpView instance = validateInstance(instanceId);
        if (instance.getProjectId() == null) {
            throw exception(FRP_INSTANCE_NO_PROJECT);
        }
        FrpServerDO server = validateServerExists(serverId);
        if (!SERVER_ENABLED.equals(server.getStatus())) {
            throw exception(FRP_SERVER_DISABLED, server.getName());
        }

        Integer remotePort = allocatePort(server, instanceId);
        String accessUrl = buildAccessUrl(server, remotePort);
        frpInstanceMapper.bindFrp(instanceId, serverId, remotePort, accessUrl);

        // 默认回 TOML（0.52+ 是新装主流），要 INI 走 /config?format=ini
        String content = FrpcConfigBuilder.build(FrpcConfigBuilder.FORMAT_TOML, server, instanceId,
                instance.getName(), instance.resolveLocalUrl(), remotePort);
        return buildConfigResp(FrpcConfigBuilder.FORMAT_TOML, instanceId, content, accessUrl, remotePort);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void disableFrp(Long instanceId) {
        validateCanManage(instanceId);
        InstanceFrpView instance = validateInstance(instanceId);
        if (!Boolean.TRUE.equals(instance.getFrpEnabled())) {
            throw exception(FRP_INSTANCE_NOT_ENABLED);
        }
        // 端口在这里归还：releaseFrp 把 frp_remote_port 置 NULL，
        // 唯一索引 uk_iot_instance_frp_port 只约束非 NULL 行，所以不会挡住下一个实例用同一个端口
        frpInstanceMapper.releaseFrp(instanceId);
    }

    /**
     * 生成客户端配置（纯生成，不落库）
     *
     * **这里返回的内容带明文 auth.token** —— frpc 必须拿到原文才能连上 frps，
     * 所以不加密；但正因如此，本方法（以及整个类的所有分支）刻意不打印 content，
     * 页面上的「复制/下载」由用户自己决定发给谁。
     */
    @Override
    public FrpConfigRespVO getConfig(Long instanceId, String format) {
        validateCanManage(instanceId);
        InstanceFrpView instance = validateInstance(instanceId);
        if (!Boolean.TRUE.equals(instance.getFrpEnabled()) || instance.getFrpRemotePort() == null) {
            throw exception(FRP_INSTANCE_NOT_ENABLED);
        }
        FrpServerDO server = validateServerExists(instance.getFrpServerId());
        String content = FrpcConfigBuilder.build(format, server, instanceId, instance.getName(),
                instance.resolveLocalUrl(), instance.getFrpRemotePort());
        String accessUrl = instance.getAccessUrl() != null && !instance.getAccessUrl().isBlank()
                ? instance.getAccessUrl()
                : buildAccessUrl(server, instance.getFrpRemotePort());
        return buildConfigResp(FrpcConfigBuilder.normalizeFormat(format), instanceId, content,
                accessUrl, instance.getFrpRemotePort());
    }

    /**
     * 刷新隧道状态（探活 access_url 的 /api/）
     *
     * 这是**隧道连通性**，不是设备可用性：我们没有设备令牌，也不需要，
     * 只要远端敢回一个 HTTP 响应（哪怕是 401），就说明
     * 「frps 收到请求 → 转发给 frpc → frpc 转到 HA」这条链路是通的。
     *
     * 因此：
     *   - 任何 HTTP 响应（含 401/403/404）都判在线，理由是 HA 的 /api/ 不带令牌必然 401；
     *   - 连接被拒 / 超时 / 域名解析失败判断开（status=3）；
     *   - 从不写 status=4「客户端未启动」：TCP 层上「frpc 没启动」和「隧道断了」
     *     长得一模一样（都是连不上），硬猜一个只会误报。这个状态留给人工标记。
     *
     * 不加 @Transactional：探活最多 3 秒，套事务会白占一个数据库连接；
     * 而且失败也要落库，抛异常回滚反而把状态写丢了。落库只有一条 UPDATE，本身原子。
     */
    @Override
    public FrpOverviewRespVO.Tunnel refreshStatus(Long instanceId) {
        validateCanManage(instanceId);
        InstanceFrpView instance = validateInstance(instanceId);
        if (!Boolean.TRUE.equals(instance.getFrpEnabled()) || instance.getFrpRemotePort() == null) {
            throw exception(FRP_INSTANCE_NOT_ENABLED);
        }
        FrpServerDO server = frpServerMapper.selectById(instance.getFrpServerId());
        String accessUrl = instance.getAccessUrl() != null && !instance.getAccessUrl().isBlank()
                ? instance.getAccessUrl()
                : (server == null ? null : buildAccessUrl(server, instance.getFrpRemotePort()));

        ProbeResult probe = accessUrl == null ? new ProbeResult(false, "实例没有访问地址，请重新启用隧道")
                : probe(accessUrl);

        LocalDateTime now = LocalDateTime.now();
        if (probe.success()) {
            frpInstanceMapper.markOnline(instanceId, FRP_ONLINE, now);
            instance.setFrpStatus(FRP_ONLINE);
            instance.setFrpLastSeen(now);
        } else {
            frpInstanceMapper.markOffline(instanceId, FRP_OFFLINE);
            instance.setFrpStatus(FRP_OFFLINE);
        }
        return toTunnel(instance, server == null ? null : server.getName(), probe.message());
    }

    @Override
    public FrpOverviewRespVO getOverview() {
        List<InstanceFrpView> list = frpInstanceMapper.selectAllEnabled();
        // 受限账号只看得到被授权的实例隧道；null = 不限权
        Set<Long> visible = instanceGrantService.getAccessibleInstanceIds(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
        if (visible != null) {
            list = list.stream().filter(item -> visible.contains(item.getId())).toList();
        }
        // 服务端名单独查一次再在内存里拼：一条 JOIN 也能做，但原生 SQL 里带 JOIN 时
        // 租户拦截器要处理两张表，出问题不好排查；服务端总数是个位数量级，多查一次无所谓
        Map<Long, String> serverNames = new HashMap<>();
        for (FrpServerDO server : frpServerMapper.selectListAll()) {
            serverNames.put(server.getId(), server.getName());
        }

        List<FrpOverviewRespVO.Tunnel> tunnels = new ArrayList<>(list.size());
        int online = 0;
        int offline = 0;
        int pending = 0;
        int clientDown = 0;
        for (InstanceFrpView instance : list) {
            Integer status = instance.getFrpStatus() == null ? 0 : instance.getFrpStatus();
            if (FRP_ONLINE.equals(status)) {
                online++;
            } else if (FRP_OFFLINE.equals(status)) {
                offline++;
            } else if (FRP_CLIENT_DOWN.equals(status)) {
                clientDown++;
            } else {
                // 0 未配置 / 1 配置已生成：对用户来说都是「还没确认能不能通」，合并成一组
                pending++;
            }
            tunnels.add(toTunnel(instance, serverNames.get(instance.getFrpServerId()), null));
        }

        FrpOverviewRespVO respVO = new FrpOverviewRespVO();
        respVO.setTotalCount(list.size());
        respVO.setOnlineCount(online);
        respVO.setDisconnectedCount(offline);
        respVO.setNotConfiguredCount(pending);
        respVO.setClientNotStartedCount(clientDown);
        respVO.setTunnels(tunnels);
        return respVO;
    }

    // ==================== 私有工具 ====================

    private InstanceFrpView validateInstance(Long instanceId) {
        InstanceFrpView instance = instanceId == null ? null : frpInstanceMapper.selectFrpView(instanceId);
        if (instance == null) {
            throw exception(INSTANCE_NOT_EXISTS);
        }
        return instance;
    }

    /** 明文 frpc 配置、启停隧道、探活都要求实例管理级授权 */
    private void validateCanManage(Long instanceId) {
        if (!instanceGrantService.canManage(
                cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId(), instanceId)) {
            throw exception(GRANT_NO_MANAGE);
        }
    }

    private FrpServerDO validateServerExists(Long id) {
        if (id == null) {
            throw exception(FRP_SERVER_NOT_EXISTS);
        }
        FrpServerDO server = frpServerMapper.selectById(id);
        if (server == null) {
            throw exception(FRP_SERVER_NOT_EXISTS);
        }
        return server;
    }

    private void validateServerNameUnique(String name, Long excludeId) {
        if (name == null || name.isBlank()) {
            return;
        }
        FrpServerDO exists = frpServerMapper.selectByName(name);
        if (exists != null && !exists.getId().equals(excludeId)) {
            throw exception(FRP_SERVER_NAME_DUPLICATE, name);
        }
    }

    /**
     * 端口区间校验
     *
     * 除了「start < end、都在 1024-65535」，还要求至少 10 个端口：
     * 只留两三个位的区间，装到第二台 HA 就用尽了，不如当场告诉用户区间填小了。
     * 错误消息里只有两个占位符（起止），容量要求写在这条注释和 VO 的 @Schema 上。
     */
    private void validatePortRange(int start, int end) {
        if (start < PORT_MIN || end > PORT_MAX || start >= end || (end - start + 1) < MIN_POOL_SIZE) {
            throw exception(FRP_PORT_RANGE_INVALID, start, end);
        }
    }

    /**
     * 服务端地址归一化：去掉协议头和结尾斜杠
     *
     * 现场很容易把 "https://frp.example.com" 整串填进来（浏览器地址栏复制），
     * 拼出来就变成 http://https://frp.example.com:20001 —— 这种地址在页面上看着「有值」，
     * 但谁也访问不通。落库前统一成裸 host[:port]，拼 access_url 时只加一次协议头。
     */
    private static String normalizeServerAddr(String serverAddr) {
        String addr = trim(serverAddr);
        if (addr.startsWith("http://")) {
            addr = addr.substring("http://".length());
        } else if (addr.startsWith("https://")) {
            addr = addr.substring("https://".length());
        }
        while (addr.endsWith("/")) {
            addr = addr.substring(0, addr.length() - 1);
        }
        return addr;
    }

    /** 服务端访问地址：整个模块只有这一处拼串，规则改一次就够 */
    private static String buildAccessUrl(FrpServerDO server, Integer remotePort) {
        return "http://" + normalizeServerAddr(server.getServerAddr()) + ":" + remotePort;
    }

    private FrpConfigRespVO buildConfigResp(String format, Long instanceId, String content,
                                            String accessUrl, Integer remotePort) {
        FrpConfigRespVO respVO = new FrpConfigRespVO();
        respVO.setFormat(format);
        respVO.setContent(content);
        respVO.setFilename(FrpcConfigBuilder.filename(format, instanceId));
        respVO.setAccessUrl(accessUrl);
        respVO.setRemotePort(remotePort);
        return respVO;
    }

    private FrpServerRespVO toRespVO(FrpServerDO server) {
        FrpServerRespVO respVO = BeanUtils.toBean(server, FrpServerRespVO.class);
        maskInPlace(respVO);
        return respVO;
    }

    /** 就地掩码：toBean 已经把明文拷进来了，这里必须覆盖掉 */
    private void maskInPlace(FrpServerRespVO respVO) {
        boolean configured = respVO.getAuthToken() != null && !respVO.getAuthToken().isBlank();
        respVO.setAuthToken(maskToken(respVO.getAuthToken()));
        respVO.setAuthTokenConfigured(configured);
        if (respVO.getRemotePortStart() != null && respVO.getRemotePortEnd() != null) {
            respVO.setPortCapacity(respVO.getRemotePortEnd() - respVO.getRemotePortStart() + 1);
        }
    }

    /**
     * token 掩码：前 6 + *** + 后 4
     *
     * 和实例的 access_token 用同一套规则（同一个运维习惯，不用记两套）。
     * 不足 10 位整个盖掉：留太多等于把密钥的形状告诉别人。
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

    private static FrpOverviewRespVO.Tunnel toTunnel(InstanceFrpView instance, String serverName, String message) {
        FrpOverviewRespVO.Tunnel tunnel = new FrpOverviewRespVO.Tunnel();
        tunnel.setInstanceId(instance.getId());
        tunnel.setInstanceName(instance.getName());
        tunnel.setServerId(instance.getFrpServerId());
        tunnel.setServerName(serverName);
        tunnel.setRemotePort(instance.getFrpRemotePort());
        tunnel.setAccessUrl(instance.getAccessUrl());
        tunnel.setStatus(instance.getFrpStatus());
        tunnel.setMessage(message);
        tunnel.setLastSeen(instance.getFrpLastSeen());
        return tunnel;
    }

    /** 探活结果：success 决定落 2 还是 3，message 直接给用户看 */
    private record ProbeResult(boolean success, String message) {
    }

    /**
     * 探 access_url 的 /api/
     *
     * 不带 Authorization 头：我们只想知道隧道通不通，不想为了探活去拿一个令牌。
     * HA 对无令牌的 /api/ 固定回 401，所以「收到任何 HTTP 响应」就算通。
     */
    private ProbeResult probe(String accessUrl) {
        String url = trimSlash(accessUrl) + "/api/";
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(PROBE_TIMEOUT)
                    .header("Accept", "text/plain, */*")
                    .GET()
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            return new ProbeResult(true, "隧道连通，目标返回 HTTP " + response.statusCode()
                    + "（只需有响应，401 也代表隧道正常）");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new ProbeResult(false, "探活被中断，请重试");
        } catch (Exception e) {
            return new ProbeResult(false, "隧道不通：" + describe(e));
        }
    }

    /**
     * 把网络异常翻译成人话
     *
     * 「connection refused」这种原文给门店运维看没有意义，
     * 要说清楚下一步该看哪儿（frpc 起没起、frps 的 remote_port 有没有被防火墙挡）。
     */
    private static String describe(Exception e) {
        if (e instanceof HttpTimeoutException) {
            return "3 秒内没有响应，可能是 frpc 客户端没启动，或 frps 的转发端口没放行";
        }
        if (e instanceof ConnectException) {
            return "连接被拒绝，通常是 frpc 客户端没在跑，或 remote_port 未在 frps 上开放";
        }
        if (e instanceof UnknownHostException) {
            return "服务端域名解析失败，请检查 server_addr 是否写对";
        }
        if (e instanceof IllegalArgumentException) {
            return "访问地址格式不正确：" + e.getMessage();
        }
        String msg = e.getMessage();
        return msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg;
    }

    private static double percentage(int used, int total) {
        if (total <= 0) {
            return 0D;
        }
        return Math.round(used * 10000.0 / total) / 100.0;
    }

    private static String trimSlash(String url) {
        String s = url == null ? "" : url.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

}
