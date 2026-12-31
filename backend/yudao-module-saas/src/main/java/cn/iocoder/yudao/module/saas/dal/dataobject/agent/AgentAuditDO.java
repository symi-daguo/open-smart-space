/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Agent 调用审计 DO
 *
 * 唯一的纯日志表：不继承 TenantBaseDO —— 那张表没有 deleted / updater / update_time，
 * 日志只增不删，被「逻辑删除」「自动更新 update_time」这些基类行为带上是纯粹的噪音。
 *
 * 这里也**不声明 tenantId 字段**：租户拦截器会在 SQL 层自动补 tenant_id，
 * 一旦 DO 里有个 null 的 tenantId，MP 的插入语句会带上 tenant_id = null 把它覆盖掉，
 * 反而撞 NOT NULL 约束。
 *
 * 写入方：
 *   ① AgentKeyService#verifyKey —— 管理面自检用的 key 校验，tool_name = "key.verify"
 *   ② AgentGatewayService —— 网关工具调用，tool_name = 真实工具名，biz_id = 被操作对象
 * 管理面只读，不提供改/删接口。
 *
 * <b>能力边界</b>
 *   0.1.37 起已经有执行入口（AgentGatewayController → /saas/agent/gateway/invoke），
 *   所以这张表现在能回答：
 *     「哪把 key、什么时候、从哪个 IP、用哪个工具、动了哪条数据（biz_id）、成功没有、耗时多少」
 *   仍然回答不了「改前是什么值」—— 那是业务表自己的操作日志（如 finance_flow）负责的事。
 *   需要精确到字段级的历史值时，去看对应业务表，不要指望审计表。
 */
@TableName("agent_audit")
@Data
public class AgentAuditDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    @Schema(description = "用的哪把 key（agent_api_key.id）")
    private Long apiKeyId;

    @Schema(description = "调用的工具名")
    private String toolName;

    /**
     * 现在是「key 前缀的 SHA-256」，前缀形如 "key:" —— 用于事后确认是哪把 key，
     * 不是调用参数。字段名叫 digest 是因为最早设计时想存参数摘要，
     * 实际工具执行还没做，先拿它承载 key 指纹。
     * 不写明文 key：日志表泄露也拿不到可用的 key。
     */
    @Schema(description = "目前存 key 前缀的 SHA-256（形如 key:xxxx），不是调用参数；接入工具执行后改为参数摘要")
    private String paramsDigest;

    /**
     * 被操作的业务对象主键。
     *
     * 只读查询（device.query / project.query / stock.query）为 null；
     * 写操作必须写：控制了哪台设备、下发了哪个场景、登记了哪张凭证。
     * 没有这一列，审计只能证明「有人调过 device.control」，
     * 不能回答「他动的是哪台灯」——那样出事照样查不出来。
     */
    @Schema(description = "被操作的业务对象主键（设备/场景/凭证 id），只读查询为空")
    private Long bizId;

    @Schema(description = "结果码：0 成功，其余见网关约定")
    private Integer resultCode;

    @Schema(description = "耗时（毫秒）")
    private Integer costMs;

    @Schema(description = "调用方 IP")
    private String ip;

    @Schema(description = "调用时间")
    private LocalDateTime createTime;

}
