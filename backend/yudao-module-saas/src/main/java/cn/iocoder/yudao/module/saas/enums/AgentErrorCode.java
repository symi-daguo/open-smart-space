/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * Agent 授权错误码（号段 1_100_020_xxx）
 *
 * 为什么单独建文件而不是塞进 IotErrorCode：
 *   IotErrorCode 是 IoT 三个子模块共用的（场景 / 实例 / 设备 / 授权），
 *   Agent 授权跟 IoT 没有从属关系 —— 机器人账号调用的是「工具」，
 *   不是 HA 实体。混在一起以后没人能说清 016 段到底归谁。
 *
 * 为什么不用 invalidParamException 凑合：
 *   这里绝大多数是业务拒绝（工具不在白名单、配额越界），
 *   报「参数错误」会让接入方以为是 SDK 用法错了，实际是权限/策略拒绝。
 */
public interface AgentErrorCode {

    // ==================== API Key 1_100_020_0xx ====================

    ErrorCode AGENT_KEY_NOT_EXISTS = new ErrorCode(1_100_020_000, "API Key 不存在");
    ErrorCode AGENT_KEY_ROBOT_REQUIRED = new ErrorCode(1_100_020_001, "请选择这把 Key 归属的机器人账号");
    ErrorCode AGENT_KEY_EXPIRE_INVALID = new ErrorCode(1_100_020_002, "到期时间必须晚于当前时间");
    ErrorCode AGENT_KEY_IP_INVALID = new ErrorCode(1_100_020_003, "IP 白名单格式不合法：「{}」，只接受 IP、CIDR 或 *，多个用英文逗号分隔");
    ErrorCode AGENT_KEY_RATE_INVALID = new ErrorCode(1_100_020_004, "限流值必须在 1-60000 之间（单位：次/分钟）");
    ErrorCode AGENT_KEY_STATUS_INVALID = new ErrorCode(1_100_020_005, "状态只能是 0 正常 / 1 停用");

    // ==================== 工具授权 1_100_020_1xx ====================

    ErrorCode AGENT_TOOL_ROBOT_REQUIRED = new ErrorCode(1_100_020_100, "请选择要为哪个机器人账号配置工具");
    ErrorCode AGENT_TOOL_NAME_INVALID = new ErrorCode(1_100_020_101, "工具「{}」不在可选清单里，请先把它加到工具清单");
    ErrorCode AGENT_TOOL_NAME_DUPLICATE = new ErrorCode(1_100_020_102, "工具「{}」重复提交了，请检查后重试");

    // ==================== 调用策略 1_100_020_2xx ====================

    ErrorCode AGENT_POLICY_ROBOT_REQUIRED = new ErrorCode(1_100_020_200, "请选择要为哪个机器人账号配置策略");
    ErrorCode AGENT_POLICY_MAX_BATCH_INVALID = new ErrorCode(1_100_020_201, "单批最大条数必须在 1-1000 之间");
    ErrorCode AGENT_POLICY_QUOTA_INVALID = new ErrorCode(1_100_020_202, "每日配额必须在 1-1000000 之间");
    ErrorCode AGENT_POLICY_STATUS_INVALID = new ErrorCode(1_100_020_203, "策略状态只能是 0 启用 / 1 停用");

    // ==================== 审计日志 1_100_020_3xx ====================

    ErrorCode AGENT_AUDIT_TIME_RANGE_INVALID = new ErrorCode(1_100_020_300, "开始时间不能晚于结束时间");

    // ==================== 工具网关 1_100_020_4xx ====================

    /**
     * 网关鉴权的失败文案刻意只说「凭据无效」。
     *
     * 区分「key 不存在」「已停用」「过期」「IP 不在白名单」等于给爆破者送反馈，
     * 试错成本从「盲猜」降成「有引导地逐个排除」。具体原因由管理面的
     * agent_audit.result_code 记录，运维自己看得到。
     */
    ErrorCode AGENT_GATEWAY_KEY_INVALID = new ErrorCode(1_100_020_400, "API Key 无效或不可用");
    ErrorCode AGENT_GATEWAY_TOOL_UNKNOWN = new ErrorCode(1_100_020_401, "工具「{}」不存在");
    ErrorCode AGENT_GATEWAY_TOOL_DENIED = new ErrorCode(1_100_020_402, "机器人账号未被授权调用工具「{}」");
    ErrorCode AGENT_GATEWAY_BATCH_EXCEEDED = new ErrorCode(1_100_020_403, "本次提交 {} 条，超过单批上限 {} 条");
    ErrorCode AGENT_GATEWAY_PARAM_INVALID = new ErrorCode(1_100_020_404, "参数「{}」不合法：{}");

    /**
     * 第二个占位符是「该换哪条通道」的指引，由网关按工具/金额拼出来。
     *
     * <p>只有「需人工确认」这四个字时，外部调用方（程序）不知道下一步该干什么，
     * 会反复重试同一个请求 —— 而网关根本没有确认重放通道。
     */
    ErrorCode AGENT_GATEWAY_NEED_CONFIRM = new ErrorCode(1_100_020_405, "工具「{}」未在网关执行：{}");

    /**
     * 机器人账号不存在或没挂部门 —— 数据边界无法确定，宁可拒绝也不放行。
     *
     * <p>放行的后果是「查询恒空（dept_id IN (0)）」和「写入不限权（assertSameDept 因
     * ownDeptId 为 null 直接 return）」同时发生，现场表现为「查不到数据但能改别人的」。
     */
    ErrorCode AGENT_GATEWAY_CALLER_NO_DEPT = new ErrorCode(1_100_020_407,
            "机器人账号（{}）不存在或未分配部门，无法确定数据范围，请先在「组织架构」里给它挂部门");

    /**
     * 工具执行失败（下游拒绝 / 设备不可达 / HA 报错）。
     *
     * 透出原始原因而不是统一「系统异常」：调用方是程序，拿到「Connection refused」
     * 可以重试或告警，拿到「系统异常」只能干瞪眼，最后变成人工挨台排查。
     */
    ErrorCode AGENT_GATEWAY_TOOL_FAILED = new ErrorCode(1_100_020_406, "工具「{}」执行失败：{}");

    /**
     * 工具所属板块已被租户关闭。
     *
     * <p>和「工具未授权」分开报：管理员排查时第一反应是查白名单，
     * 如果只给 211，会反复在授权页找问题，实际开关在「板块管理」。
     */
    ErrorCode AGENT_GATEWAY_MODULE_DISABLED = new ErrorCode(1_100_020_408,
            "板块「{}」已关闭，工具「{}」不可用；如需使用请先在「板块管理」中启用");

    // ==================== 大模型配置（1_100_020_5xx） ====================

    ErrorCode AGENT_LLM_CONFIG_NOT_EXISTS = new ErrorCode(1_100_020_500, "模型配置不存在，可能已被删除");
    ErrorCode AGENT_LLM_NAME_BLANK = new ErrorCode(1_100_020_501, "请填写配置名称，例如「DeepSeek 主力」");
    ErrorCode AGENT_LLM_NAME_DUPLICATE = new ErrorCode(1_100_020_502, "配置名称「{}」已存在，换一个名字");
    ErrorCode AGENT_LLM_PROVIDER_INVALID = new ErrorCode(1_100_020_503, "不支持的厂商「{}」");
    ErrorCode AGENT_LLM_BASE_URL_BLANK = new ErrorCode(1_100_020_504, "请填写接口地址（OpenAI 兼容的 base_url，本地模型填内网地址）");
    ErrorCode AGENT_LLM_BASE_URL_INVALID = new ErrorCode(1_100_020_505, "接口地址必须以 http:// 或 https:// 开头");
    ErrorCode AGENT_LLM_MODEL_BLANK = new ErrorCode(1_100_020_506, "请填写模型名，例如 deepseek-chat、qwen2.5:7b");
    ErrorCode AGENT_LLM_TEMPERATURE_INVALID = new ErrorCode(1_100_020_507, "温度必须在 0 到 2 之间");
    ErrorCode AGENT_LLM_MAX_TOKENS_INVALID = new ErrorCode(1_100_020_508, "最大回复长度必须在 64 到 32768 之间");
    ErrorCode AGENT_LLM_TOOL_INVALID = new ErrorCode(1_100_020_509, "工具「{}」不在可选清单里");
    ErrorCode AGENT_LLM_TEST_FAILED = new ErrorCode(1_100_020_510, "连接失败：{}");
    ErrorCode AGENT_LLM_DEPLOY_TYPE_INVALID = new ErrorCode(1_100_020_511, "部署方式只能是 cloud（云端）或 local（本地）");
    ErrorCode AGENT_LLM_DEFAULT_DISABLED = new ErrorCode(1_100_020_512, "「{}」还没启用，先启用再设为默认");

    // ==================== 对话日志（1_100_020_6xx） ====================

    /**
     * 「不存在」与「不是你的」刻意用同一句话：
     * 分开说等于提供了一个探测接口 —— 逐个 id 试就能确认别人的会话是否存在。
     */
    ErrorCode AGENT_CHAT_SESSION_NOT_EXISTS = new ErrorCode(1_100_020_600,
            "对话记录不存在，或不属于当前账号");

    // ==================== AI 能力与用量（1_100_020_7xx） ====================

    ErrorCode AI_SCENE_REQUIRED = new ErrorCode(1_100_020_700, "业务场景不能为空");
    ErrorCode AI_CAPABILITY_INVALID = new ErrorCode(1_100_020_701, "能力标识只能是 llm / asr / ocr");
    ErrorCode AI_BASE_URL_INVALID = new ErrorCode(1_100_020_702, "接口地址必须以 http:// 或 https:// 开头");
    ErrorCode AI_MODEL_TOO_LONG = new ErrorCode(1_100_020_703, "模型名最长 96 字符");
    ErrorCode AI_EXTRA_TOO_LONG = new ErrorCode(1_100_020_704, "附加配置最长 2000 字符");
}
