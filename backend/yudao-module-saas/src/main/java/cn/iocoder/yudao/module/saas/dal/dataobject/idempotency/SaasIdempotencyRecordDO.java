/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.idempotency;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 关键写接口幂等记录 DO。
 *
 * <p>Redis 是 24h 内的主路径；本表是 Redis 丢失 / 重启后的 DB 兜底：
 * 同租户 + 用户 + 幂等键只保留一条有效记录，过期记录不再参与回放。
 *
 * <p>失败请求不落记录：业务抛异常或返回失败码时，只清掉 Redis 处理中锁，
 * 不在本表留半成品，避免把一次失败结果误回放给下一次重试。
 */
@TableName("saas_idempotency_record")
@Data
@EqualsAndHashCode(callSuper = true)
public class SaasIdempotencyRecordDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 幂等键：请求头 X-Request-Id 或 Idempotency-Key */
    private String idemKey;

    /** 发起请求的后台用户编号；匿名按 0 */
    private Long userId;

    /** 请求方法（POST / PUT / DELETE） */
    private String method;

    /** 请求业务路径 */
    private String path;

    /** 请求体 SHA-256 哈希；同 key 不同哈希拒绝 */
    private String bodyHash;

    /** 成功响应业务码（0） */
    private Integer responseCode;

    /** 成功响应 JSON 原文（截断 256KB 内回放） */
    private String responseBody;

    /** 记录过期时间；过期后同 key 可重新写入 */
    private LocalDateTime expireTime;
}
