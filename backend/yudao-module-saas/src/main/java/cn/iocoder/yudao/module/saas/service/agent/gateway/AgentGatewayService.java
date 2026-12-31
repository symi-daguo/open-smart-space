/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentInvokeReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentInvokeRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentApiKeyDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentToolDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentToolMapper;
import cn.iocoder.yudao.module.saas.framework.module.ModuleRegistry;
import cn.iocoder.yudao.module.saas.service.agent.AgentKeyService;
import cn.iocoder.yudao.module.saas.service.system.ModuleService;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_CALLER_NO_DEPT;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_KEY_INVALID;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_MODULE_DISABLED;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_NEED_CONFIRM;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_TOOL_DENIED;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_TOOL_UNKNOWN;

/**
 * Agent 工具网关 —— 唯一能用 API Key 碰业务数据的入口
 *
 * <b>职责顺序（每一步都要留痕）</b>
 *   ① 鉴权：委托 AgentKeyService.authenticate（key/IP/停用/过期/策略/配额/限流）
 *   ② 切上下文：把机器人账号当成「登录用户」塞进安全上下文 + 租户上下文
 *   ③ 工具校验：在清单里 → 该账号被授权 → 不需要人工确认
 *   ④ 执行：交给 AgentToolHandler
 *   ⑤ 写审计：真实工具名 + 入参摘要 + 被操作对象 bizId
 *
 * <b>为什么②必须做</b>
 *   下游所有 Service 的实例级授权（getAccessibleInstanceIds）和租户隔离
 *   都是读 SecurityContext / TenantContextHolder 的。网关不设上下文的话，
 *   设备列表会因为「当前用户为 null」返回空集，租户过滤会直接失效 —— 变成跨租户读。
 *   把 robotUserId 当成登录用户，等于让 agent 复用人类用户的全部数据边界，
 *   不需要在网关里重写一套过滤规则（两套规则早晚漂移）。
 *
 * <b>审计结果码</b>
 *   0 成功；1-8 鉴权类（见 AgentKeyService.AUDIT_*）；210-215 网关类（见本类常量）
 */
@Slf4j
@Service
public class AgentGatewayService {

    /** 工具名不在清单里 */
    public static final int RESULT_TOOL_UNKNOWN = 210;
    /** 机器人账号没被授权调用该工具 */
    public static final int RESULT_TOOL_DENIED = 211;
    /** 工具要求人工确认，网关不执行 */
    public static final int RESULT_NEED_CONFIRM = 212;
    /** 工具执行抛异常（参数错、业务校验失败、下游故障） */
    public static final int RESULT_EXECUTE_ERROR = 213;
    /** 请求体不合法：JSON 坏了、必填字段空 —— 进不到业务代码，但仍要留痕 */
    public static final int RESULT_MALFORMED_REQUEST = 214;
    /** 调用方身份不可用：机器人账号不存在 / 未挂部门，无法确定数据边界 */
    public static final int RESULT_CALLER_INVALID = 215;
    /** 工具所属板块已被关闭 —— 和「未授权」分开，便于管理员定位 */
    public static final int RESULT_MODULE_DISABLED = 216;

    private final Map<String, AgentToolHandler> handlerMap = new HashMap<>();

    @Resource
    private AgentKeyService agentKeyService;
    @Resource
    private AgentToolMapper agentToolMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private ModuleService moduleService;

    /**
     * 单笔金额确认阈值（元）。超过它，网关一律不执行。
     *
     * <p>为什么需要单独一条：{@code agent_policy.max_batch_size} 只管「一次提交几条」，
     * 管不到金额 —— 一条 500 万的支出凭证和一条 500 元的凭证在条数上完全一样。
     * 网关没有「确认后重放」的通道（{@link #RESULT_NEED_CONFIRM} 直接拒），
     * 所以大额只能拒掉并指引调用方换站内助手人工确认，不是简单拒绝业务。
     */
    @Value("${saas.agent.finance.confirm-amount-threshold:10000}")
    private BigDecimal confirmAmountThreshold = new BigDecimal("10000");

    public AgentGatewayService(List<AgentToolHandler> handlers) {
        for (AgentToolHandler handler : handlers) {
            AgentToolHandler previous = handlerMap.put(handler.toolName(), handler);
            if (previous != null) {
                // 同一个工具名注册两次说明有人复制了执行器没改 toolName，
                // 静默让后者覆盖前者会造成「改了代码但不生效」的诡异现象
                throw new IllegalStateException("Agent 工具重复注册：" + handler.toolName());
            }
        }
    }

    /** 该工具是否真有执行器；MCP tools/list 只暴露能跑通的工具 */
    public boolean supports(String toolName) {
        return handlerMap.containsKey(toolName);
    }

    public AgentInvokeRespVO invoke(String plainKey, AgentInvokeReqVO reqVO, String ip,
                                    Long headerTenantId, HttpServletRequest request) {
        long start = System.currentTimeMillis();
        String toolName = reqVO.getToolName();
        Map<String, Object> params = reqVO.getParams() == null ? Map.of() : reqVO.getParams();

        AgentKeyService.AgentAuthResult auth = agentKeyService.authenticate(plainKey, ip);
        if (!auth.isOk()) {
            auditFailure(auth, toolName, ip, headerTenantId, start);
            // 不告诉调用方具体原因（不存在/停用/过期/IP 不符都一样），原因只在审计里
            throw exception(AGENT_GATEWAY_KEY_INVALID);
        }

        AgentApiKeyDO key = auth.getKey();
        /*
         * key 查询已经忽略租户（避免缺 tenant-id 时 NPE），所以这里必须显式校验
         * 请求头租户与 key 归属一致，否则 A 租户的 key 可以带着 B 租户的头跨租户调用。
         * 不一致按「key 无效」处理，不暴露具体原因。
         */
        Long requestTenantId = TenantContextHolder.getTenantId();
        if (requestTenantId != null && !requestTenantId.equals(key.getTenantId())) {
            auditFailure(auth, toolName, ip, requestTenantId, start);
            throw exception(AGENT_GATEWAY_KEY_INVALID);
        }
        return executeWithKey(key, toolName, params, ip, request);
    }

    /**
     * 已鉴权的执行入口 —— 给 MCP 复用。
     *
     * <p>MCP 的 tools/call 在协议层已经用同一个 key 鉴过权，如果这里再调一次
     * {@link #invoke}，会重复写 lastUsedAt、重复扣限流配额，调用方看到的配额
     * 是一半。所以把「鉴权之后」的部分单独暴露，鉴权只做一次。
     */
    public AgentInvokeRespVO executeWithKey(AgentApiKeyDO key, String toolName,
                                            Map<String, Object> params, String ip,
                                            HttpServletRequest request) {
        long start = System.currentTimeMillis();
        Long previousTenantId = TenantContextHolder.getTenantId();
        try {
            bindCaller(key, request);

            AgentToolHandler handler = handlerMap.get(toolName);
            if (handler == null) {
                writeAudit(key, toolName, params, null, ip, RESULT_TOOL_UNKNOWN, start);
                throw exception(AGENT_GATEWAY_TOOL_UNKNOWN, toolName);
            }

            // 板块关掉后，工具必须跟着下架：否则菜单和接口都隐藏了，机器人仍能改设备
            String module = ModuleRegistry.moduleOfTool(toolName);
            if (module != null && !moduleService.isEnabled(module)) {
                writeAudit(key, toolName, params, null, ip, RESULT_MODULE_DISABLED, start);
                throw exception(AGENT_GATEWAY_MODULE_DISABLED,
                        ModuleRegistry.nameOf(module), toolName);
            }

            AgentToolDO grant = findGrant(key.getRobotUserId(), toolName);
            if (grant == null || !Boolean.TRUE.equals(grant.getEnabled())) {
                writeAudit(key, toolName, params, null, ip, RESULT_TOOL_DENIED, start);
                throw exception(AGENT_GATEWAY_TOOL_DENIED, toolName);
            }
            if (Boolean.TRUE.equals(grant.getNeedConfirm())) {
                writeAudit(key, toolName, params, null, ip, RESULT_NEED_CONFIRM, start);
                throw exception(AGENT_GATEWAY_NEED_CONFIRM, toolName, confirmHintOf(toolName, params));
            }
            // 阈值判定和 need_confirm 分开：管理员可以关掉 need_confirm（让机器人直接记账），
            // 但「单笔大额」这条硬闸不能跟着一起被关掉，否则关开关等于同时关掉金额上限
            BigDecimal amount = amountOf(params);
            if (amount != null && confirmAmountThreshold != null && amount.compareTo(confirmAmountThreshold) >= 0) {
                writeAudit(key, toolName, params, null, ip, RESULT_NEED_CONFIRM, start);
                throw exception(AGENT_GATEWAY_NEED_CONFIRM, toolName, confirmHintOf(toolName, params));
            }

            /*
             * 把机器人账号的部门一起带进执行上下文：VoucherCreateTool 这类写工具会用 ctx.assertDept
             * 再校验一次目标门店，避免网关这条通道绕过部门范围。
             */
            AgentCallContext ctx = new AgentCallContext(key.getRobotUserId(), key.getTenantId(),
                    agentKeyService.getMaxBatchSize(key.getRobotUserId()), key.getName(),
                    SecurityFrameworkUtils.getLoginUserDeptId());
            AgentToolResult result = handler.execute(params, ctx);

            writeAudit(key, toolName, result.getParamsText(), result.getBizId(), ip, 0, start);

            AgentInvokeRespVO resp = new AgentInvokeRespVO();
            resp.setToolName(toolName);
            resp.setBizId(result.getBizId());
            resp.setData(result.getData());
            resp.setCostMs((int) Math.min(Integer.MAX_VALUE, System.currentTimeMillis() - start));
            return resp;
        } catch (ServiceException e) {
            // 业务拒绝（工具未授权/参数不合法/下游校验失败）：审计已在上面各分支写过，
            // 这里只在「执行器内部抛的」情况下补一条，避免重复落两条
            if (!isGatewayRejection(e)) {
                // 调用方身份问题单独记一个结果码：它和「业务校验失败」的处置完全不同
                // （前者要运维去补部门，后者是调用方的参数问题）
                int code = e.getCode() == AGENT_GATEWAY_CALLER_NO_DEPT.getCode()
                        ? RESULT_CALLER_INVALID : RESULT_EXECUTE_ERROR;
                writeAudit(key, toolName, params.toString(), null, ip, code, start);
            }
            throw e;
        } catch (RuntimeException e) {
            writeAudit(key, toolName, params.toString(), null, ip, RESULT_EXECUTE_ERROR, start);
            log.warn("[invoke][key({}) tool({}) 执行异常]", key.getId(), toolName, e);
            throw e;
        } finally {
            unbindCaller(previousTenantId);
        }
    }

    /**
     * 把机器人账号伪装成「登录用户」
     *
     * 用 setLoginUser 而不是直接操作 SecurityContextHolder：它会顺带写 request 属性，
     * 让 ApiAccessLogFilter 这类在 Security 之前执行的组件也能拿到用户编号。
     *
     * <b>必须把 deptId 一起塞进去</b>：机器人的数据边界来自它绑定的账号本身，
     * 不能靠「没设 dept = 不限权」。只设 id/tenantId 会导致两个反向故障：
     *   ① 查询侧 {@code DeptScopeUtils.applyScope} 走「未挂部门」分支，收束成 dept_id IN (0)
     *      —— 库里根部门是 100 不是 0，结果恒为空（看着像「没数据」，其实是数据范围没配）；
     *   ② 写入侧 {@code assertSameDept} 因为 ownDeptId == null 直接放行 —— 可以往任意门店写。
     * 角色不用塞：{@code SecurityFrameworkServiceImpl.hasAnyRoles} 是按 userId 查库+缓存的，
     * 只要 robotUserId 是真的 system_users.id，超管判定照样成立。
     */
    private void bindCaller(AgentApiKeyDO key, HttpServletRequest request) {
        TenantContextHolder.setTenantId(key.getTenantId());
        LoginUser loginUser = new LoginUser();
        loginUser.setId(key.getRobotUserId());
        loginUser.setTenantId(key.getTenantId());
        loginUser.setUserType(UserTypeEnum.ADMIN.getValue());

        AdminUserRespDTO robotUser = adminUserApi.getUser(key.getRobotUserId());
        Long deptId = robotUser == null ? null : robotUser.getDeptId();
        if (deptId != null) {
            Map<String, String> info = new HashMap<>();
            info.put(LoginUser.INFO_KEY_DEPT_ID, String.valueOf(deptId));
            // 先补 info 再进安全上下文：SecurityFrameworkUtils.getLoginUserDeptId 读的就是这份 info
            loginUser.setInfo(info);
        }
        SecurityFrameworkUtils.setLoginUser(loginUser, request);

        // 没挂部门又不是超管：不能放它继续跑。
        // 放行的后果是「查询恒空 + 写入不限权」两个反向故障同时发生，而且现场看不出根因。
        if (deptId == null && !DeptScopeUtils.isSuperAdmin()) {
            log.warn("[bindCaller][机器人账号({}) 未挂部门，拒绝调用]", key.getRobotUserId());
            throw exception(AGENT_GATEWAY_CALLER_NO_DEPT, key.getRobotUserId());
        }
    }

    /**
     * 212 的补充说明：告诉调用方「该换哪条通道」，否则拿到一句「需人工确认」不知道下一步
     */
    private String confirmHintOf(String toolName, Map<String, Object> params) {
        BigDecimal amount = amountOf(params);
        if (amount != null && confirmAmountThreshold != null
                && amount.compareTo(confirmAmountThreshold) >= 0) {
            return "本次金额 " + amount.toPlainString() + " 元已达到单笔确认阈值 "
                    + confirmAmountThreshold.toPlainString() + " 元，网关无确认重放通道，"
                    + "请在站内助手确认后执行";
        }
        if (toolName != null && toolName.startsWith("finance.")) {
            return "该工具涉及资金，需在站内助手确认执行（网关不提供确认重放）";
        }
        return "请在站内助手或后台页面确认后执行";
    }

    /** 从工具参数里取金额；不是金额类工具返回 null */
    private static BigDecimal amountOf(Map<String, Object> params) {
        Object raw = params == null ? null : params.get("amount");
        if (raw == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            // 金额格式不合法交给下游工具报「参数不合法」，这里不越权造错误
            return null;
        }
    }

    private void unbindCaller(Long previousTenantId) {
        SecurityContextHolder.clearContext();
        if (previousTenantId != null) {
            TenantContextHolder.setTenantId(previousTenantId);
        } else {
            TenantContextHolder.clear();
        }
    }

    private AgentToolDO findGrant(Long robotUserId, String toolName) {
        List<AgentToolDO> grants = agentToolMapper.selectListByRobotUserId(robotUserId);
        for (AgentToolDO grant : grants) {
            if (toolName.equals(grant.getToolName())) {
                return grant;
            }
        }
        return null;
    }

    /**
     * 记录「请求还没进业务代码就失败」的情况：body 解析不出来、@Valid 不过。
     *
     * 为什么必须单独记：这类请求根本进不到 {@link #invoke}，
     * 全局异常处理器只打一条 warn 日志就返回 400 —— 意味着**任何人可以用畸形请求
     * 无限探测网关而不留任何审计痕迹**（实测：空 toolName 与坏 JSON 各打一次，
     * agent_audit 条数 128 → 128 不变）。
     *
     * key 也不做校验：请求都没解析成功，按「谁发来的」记前缀摘要 + IP 就够了；
     * 校验失败反而会多一次开销，而这条记录的价值在追查而不是拦截。
     */
    public void auditMalformedRequest(String plainKey, Long headerTenantId, String ip, String reason) {
        long now = System.currentTimeMillis();
        String prefixDigest = StrUtil.isBlank(plainKey)
                ? null
                : AgentKeyService.digestOf("key:" + StrUtil.maxLength(plainKey, 16));
        try {
            agentKeyService.writeAudit(null, headerTenantId != null ? headerTenantId : 0L,
                    "gateway.malformed", prefixDigest, null, ip, RESULT_MALFORMED_REQUEST, now);
        } catch (Exception e) {
            // 审计写不进去也不能把 400 变成 500 —— 调用方本来就发错了请求
            log.warn("[auditMalformedRequest][ip({}) reason({}) 写审计失败]", ip, reason, e);
        }
    }

    /** 鉴权阶段就失败：此时 key 可能是 null（前缀都没命中），租户只能靠请求头兜底 */
    private void auditFailure(AgentKeyService.AgentAuthResult auth, String toolName, String ip,
                              Long headerTenantId, long start) {        AgentApiKeyDO key = auth.getKey();
        Long tenantId = key != null ? key.getTenantId()
                : (headerTenantId != null ? headerTenantId : 0L);
        agentKeyService.writeAudit(key == null ? null : key.getId(), tenantId,
                StrUtil.blankToDefault(toolName, "unknown"), null, null, ip,
                auth.getDenyCode(), start);
    }

    private void writeAudit(AgentApiKeyDO key, String toolName, Object params, Long bizId,
                            String ip, int resultCode, long start) {
        String paramsText = params instanceof String text ? text : String.valueOf(params);
        agentKeyService.writeAudit(key.getId(), key.getTenantId(), toolName,
                AgentKeyService.digestOf(paramsText), bizId, ip, resultCode, start);
    }

    /** 识别「已经在分支里写过审计」的网关拒绝码，避免一条失败落两条记录 */
    private boolean isGatewayRejection(ServiceException e) {
        int code = e.getCode();
        return code == cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_TOOL_UNKNOWN.getCode()
                || code == cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_TOOL_DENIED.getCode()
                || code == cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_NEED_CONFIRM.getCode();
    }

}
