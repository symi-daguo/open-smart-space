/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.agent;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Agent / 知识库「对话会话」DO（crm_agent_chat_session）
 *
 * 一个会话 = 某个人在某个来源下的一段连续提问。job 与 kb 共用一张表，
 * 用 {@link #source} 区分（1=经营助手 2=知识问答），避免两套几乎一样的表各写一份 Service。
 *
 * <b>为什么不继承 BaseDO</b>
 *   基类会带 creator / updater（本表没有这两列，MP 拼进 SQL 直接报 column does not exist），
 *   create_time / update_time 又需要自己控制（会话被追加消息时要刷 update_time）。
 *   这里只保留表里真实存在的字段，插入时 create_time 用库默认 now()。
 *
 * <b>关于 tenant_id</b>
 *   表有 tenant_id（NOT NULL），但本 DO 不是 TenantBaseDO 的子类。
 *   实测（见 AgentAuditDO 的注释与 AgentKeyService#writeAudit）：租户拦截器对「有 DO 但非
 *   TenantBaseDO」的表仍然会补 tenant_id 条件；但插入语句是否带 tenant_id 取决于实体字段是否为 null ——
 *   只要实体里 set 了值，MP 就会显式写入，拦截器不再重复补。所以：
 *     · 插入前必须显式 setTenantId(当前租户)；
 *     · 查询也显式带 tenant_id，不依赖拦截器（两层保险，跨租户读对话是严重事故）。
 */
@TableName("crm_agent_chat_session")
@Data
public class AgentChatSessionDO implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 租户编号 */
    private Long tenantId;

    /** 会话归属用户；同一租户多业务员各看各的 */
    private Long userId;

    /** 来源：1=经营助手 2=知识问答 */
    private Integer source;

    /** 列表标题：首条提问前 40 字 */
    private String title;

    /** 最后活跃时间：首页最近会话与按天筛选都按它排 */
    private LocalDateTime lastTime;

    /** 消息条数（问 + 答各算一条） */
    private Integer msgCount;

    /** 归档客户编号（可选，对话绑定客户后回填） */
    private Long customerId;

    /** 归档项目编号（可选，对话绑定项目后回填） */
    private Long projectId;

    /** 所属门店编号（按客户/项目回填，数据范围收束依据） */
    private Long deptId;

    /**
     * 逻辑删除标记。必须是 Integer（smallint），
     * 全局 logic-not-delete-value=0 是整数字面量，boolean 列会报 boolean = integer。
     */
    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

}
