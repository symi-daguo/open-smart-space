/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.ai;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * AI 调用用量账本 DO。
 *
 * <p>按 {@code requestId} 幂等记账：同租户 + 同 requestId 只保留一条，
 * 重复上报直接返回已有记录编号，不重复累计 token / 费用。
 *
 * <p>状态口径：1 成功 / 2 失败 / 3 降级。
 */
@TableName("ai_usage_record")
@Data
@EqualsAndHashCode(callSuper = true)
public class AiUsageRecordDO extends TenantBaseDO {

    /** 成功 */
    public static final int STATUS_SUCCESS = 1;
    /** 失败 */
    public static final int STATUS_FAILED = 2;
    /** 降级 */
    public static final int STATUS_FALLBACK = 3;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 调用后台用户编号；公开 / 匿名调用可为空 */
    private Long userId;

    /** 业务场景，如 chat / extract / summary */
    private String scene;

    /** 模型厂商（openai / ollama / custom 等） */
    private String provider;

    /** 实际模型名 */
    private String model;

    /** 调用请求编号；同租户同 requestId 不重复记账 */
    private String requestId;

    /** 输入 token 数 */
    private Integer promptTokens;

    /** 输出 token 数 */
    private Integer completionTokens;

    /** 总 token 数（空 / 0 时 = prompt + completion） */
    private Integer totalTokens;

    /** 本次费用（元，按能力配置单价计算；无配置按 0） */
    private BigDecimal amount;

    /** 费用币种，默认 CNY */
    private String currency;

    /** 1=成功 2=失败 3=降级 */
    private Integer status;

    /** 调用耗时毫秒 */
    private Integer durationMs;

    /** 失败 / 降级原因（截断 255） */
    private String errorMsg;
}
