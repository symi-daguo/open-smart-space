/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent.gateway;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_BATCH_EXCEEDED;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.AGENT_GATEWAY_PARAM_INVALID;

/**
 * 工具调用上下文 + 参数取值工具
 *
 * 参数一律从 {@code Map<String, Object>} 里按名取：Agent 传的是 JSON，
 * 强类型 VO 在每个工具上都要重写一遍，收益不抵成本，反而多一层「字段名对不上」的坑。
 *
 * 所有取值方法要么返回默认值，要么抛 AGENT_GATEWAY_PARAM_INVALID ——
 * **绝不返回 null 让下游 NPE**：网关对外，NPE 会变成 500，调用方看不到任何有用信息。
 */
@Getter
public class AgentCallContext {

    /** 机器人账号编号（agent_api_key.robot_user_id） */
    private final Long robotUserId;

    /** 该 key 所属租户 */
    private final Long tenantId;

    /** 单批上限，来自调用策略；默认 100 */
    private final int maxBatchSize;

    /** 调用的 key 名称，仅用于结果回显，便于调用方对账 */
    private final String keyName;

    /**
     * 调用方所属部门（站内助手 = 登录用户部门；网关 = 机器人账号部门）。
     *
     * <p>工具执行不能只依赖参数里的 deptId —— 模型可以编一个别的门店。
     * 写操作落地前用 {@link #assertDept(Long)} 按当前调用方数据范围再校验一次。
     */
    private final Long deptId;

    public AgentCallContext(Long robotUserId, Long tenantId, int maxBatchSize, String keyName) {
        this(robotUserId, tenantId, maxBatchSize, keyName, null);
    }

    public AgentCallContext(Long robotUserId, Long tenantId, int maxBatchSize, String keyName, Long deptId) {
        this.robotUserId = robotUserId;
        this.tenantId = tenantId;
        this.maxBatchSize = maxBatchSize;
        this.keyName = keyName;
        this.deptId = deptId;
    }

    /**
     * 校验目标部门是否在调用方数据范围内（本部门 + 下级；超管不限）。
     *
     * <p>直接复用 {@link DeptScopeUtils#assertSameDept(Long)}，与后台写入同一套口径，
     * 避免助手里再维护一份「能写哪些门店」的规则。越权时抛 IllegalArgumentException，
     * 由调用方转成业务错误。
     */
    public void assertDept(Long targetDeptId) {
        DeptScopeUtils.assertSameDept(targetDeptId);
    }

    // ==================== 必填 ====================

    public Long requireLong(Map<String, Object> params, String name) {
        Long value = optLong(params, name);
        if (value == null) {
            throw exception(AGENT_GATEWAY_PARAM_INVALID, name, "必填，且必须是整数");
        }
        return value;
    }

    public String requireString(Map<String, Object> params, String name) {
        String value = optString(params, name);
        if (StrUtil.isBlank(value)) {
            throw exception(AGENT_GATEWAY_PARAM_INVALID, name, "必填，且不能为空");
        }
        return value;
    }

    public BigDecimal requireDecimal(Map<String, Object> params, String name) {
        BigDecimal value = optDecimal(params, name);
        if (value == null) {
            throw exception(AGENT_GATEWAY_PARAM_INVALID, name, "必填，且必须是数字");
        }
        return value;
    }

    // ==================== 选填 ====================

    public Long optLong(Map<String, Object> params, String name) {
        Object raw = params == null ? null : params.get(name);
        if (raw == null || StrUtil.isBlank(String.valueOf(raw))) {
            return null;
        }
        if (raw instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            throw exception(AGENT_GATEWAY_PARAM_INVALID, name, "必须是整数，实际是「" + raw + "」");
        }
    }

    public Integer optInt(Map<String, Object> params, String name) {
        Long value = optLong(params, name);
        return value == null ? null : value.intValue();
    }

    public String optString(Map<String, Object> params, String name) {
        Object raw = params == null ? null : params.get(name);
        if (raw == null) {
            return null;
        }
        String value = String.valueOf(raw).trim();
        return value.isEmpty() ? null : value;
    }

    public BigDecimal optDecimal(Map<String, Object> params, String name) {
        Object raw = params == null ? null : params.get(name);
        if (raw == null || StrUtil.isBlank(String.valueOf(raw))) {
            return null;
        }
        if (raw instanceof BigDecimal decimal) {
            return decimal;
        }
        if (raw instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        try {
            return new BigDecimal(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            throw exception(AGENT_GATEWAY_PARAM_INVALID, name, "必须是数字，实际是「" + raw + "」");
        }
    }

    public Boolean optBool(Map<String, Object> params, String name) {
        Object raw = params == null ? null : params.get(name);
        if (raw == null) {
            return null;
        }
        if (raw instanceof Boolean b) {
            return b;
        }
        return Boolean.parseBoolean(String.valueOf(raw).trim());
    }

    /** 分页参数：pageNo 从 1 开始，pageSize 上限 200，防止一次拉爆内存 */
    public int pageNo(Map<String, Object> params) {
        Integer value = optInt(params, "pageNo");
        return value == null || value < 1 ? 1 : value;
    }

    public int pageSize(Map<String, Object> params) {
        Integer value = optInt(params, "pageSize");
        if (value == null || value < 1) {
            return 20;
        }
        return Math.min(value, 200);
    }

    /**
     * 批量入参校验：一次提交条数不能超过策略里的 maxBatchSize
     *
     * 存在的理由：单批上限这个字段以前只存库里没人读，等于装饰。
     * 有了网关之后它是真实的保护 —— 一条 device.control 打 5000 台设备，
     * HA 会串行跑几分钟，期间整个实例的响应都被拖住。
     */
    public void checkBatch(int size, String paramName) {
        if (size > maxBatchSize) {
            throw exception(AGENT_GATEWAY_BATCH_EXCEEDED, size, maxBatchSize);
        }
        if (size <= 0) {
            throw exception(AGENT_GATEWAY_PARAM_INVALID, paramName, "至少需要 1 项");
        }
    }

}
