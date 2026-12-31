/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.agent;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * Agent API Key DO
 *
 * 只存 hash 不存明文：库被读走（备份、慢查询日志、DBA 顺手 select *）也拿不到能用的 key。
 * key_prefix 存的是明文的**前 16 位**，作用有两个：
 *   1. 列表页要能让管理员认出「这是哪把 key」；
 *   2. 校验时先用前缀把候选行缩到 1 行，再做 SHA-256 比对，避免全表扫。
 * 前缀本身不足以推回原文（后面还有 16 位随机 hex），所以可以明文存。
 *
 * 为什么是 16 位而不是 8 位：key_prefix 上有唯一索引（uk_agent_key_prefix），
 * 只存 8 位（"sk-" + 5 位 hex）大约 100 万种取值，几千把 key 起就会撞唯一键、创建直接失败。
 * 存满字段容量 16 位（"sk-" + 13 位 hex ≈ 52 bit）后碰撞概率可以忽略。
 */
@TableName("agent_api_key")
@Data
@EqualsAndHashCode(callSuper = true)
public class AgentApiKeyDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "归属的机器人账号（system_users.id）")
    private Long robotUserId;

    @Schema(description = "明文 key 的前 16 位，用于列表识别与校验定位")
    private String keyPrefix;

    @Schema(description = "SHA-256 十六进制摘要（64 字符）")
    private String keyHash;

    @Schema(description = "备注名，便于管理员区分用途")
    private String name;

    @Schema(description = "到期时间，为空表示长期有效")
    private LocalDateTime expiresAt;

    @Schema(description = "最后一次校验成功的时间")
    private LocalDateTime lastUsedAt;

    @Schema(description = "IP 白名单，英文逗号分隔，支持 IP / CIDR / *，为空表示不限")
    private String ipWhitelist;

    @Schema(description = "每分钟最大调用次数")
    private Integer rateLimit;

    @Schema(description = "状态：0 正常 1 停用")
    private Integer status;

}
