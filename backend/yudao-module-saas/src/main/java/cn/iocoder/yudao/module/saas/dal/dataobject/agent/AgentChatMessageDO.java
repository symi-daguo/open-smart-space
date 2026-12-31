/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.agent;

import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.apache.ibatis.type.JdbcType;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Agent / 知识库「对话消息」DO（crm_agent_chat_message）
 *
 * 一问一答各一行（role 1=user 2=assistant），挂在 {@link AgentChatSessionDO} 下。
 *
 * <b>为什么不继承 BaseDO</b>：同 AgentChatSessionDO —— 表里没有 creator / updater。
 *
 * <b>tool_steps / refs 为什么是 String 而不是 List</b>
 *   列是 jsonb，必须由 {@link JsonbTypeHandler} 以 PGobject(jsonb) 绑定，
 *   直接用 String 拼 SQL 会报 "column is of type jsonb but expression is of type character varying"。
 *   Handler 的泛型就是 String，所以 DO 里保存 JSON 原文，转 List 的动作放在 Service 的 VO 转换里。
 *
 * <b>jdbcType = OTHER 不能省</b>
 *   MyBatis 的 BaseTypeHandler 在参数为 null 且未指定 jdbcType 时会抛
 *   "JDBC requires that the JdbcType must be specified for all nullable parameters"。
 *   而「问答没有工具步骤（kb）」「没有引用（agent）」都是正常路径，null 一定会出现。
 *
 * <b>autoResultMap = true 不能省</b>
 *   没有它，@TableField(typeHandler=...) 只在写入生效，读回时 jsonb 不会经过 handler。
 */
@TableName(value = "crm_agent_chat_message", autoResultMap = true)
@Data
public class AgentChatMessageDO implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 租户编号；插入前显式 set（同 AgentChatSessionDO 的说明） */
    private Long tenantId;

    /** 所属会话 crm_agent_chat_session.id */
    private Long sessionId;

    /** 提问人；越权校验与日历统计都按它过滤 */
    private Long userId;

    /** 来源：1=经营助手 2=知识问答 */
    private Integer source;

    /** 角色：1=用户 2=助手 */
    private Integer role;

    /** 正文：用户问题或助手答案原文 */
    private String content;

    /** agent 的工具调用链 JSON 数组：[{tool,label,ok,note}]；kb 为 null */
    @TableField(value = "tool_steps", typeHandler = JsonbTypeHandler.class, jdbcType = JdbcType.OTHER)
    private String toolSteps;

    /** kb 的引用 JSON 数组：[{title,content,score,headingPath}]；agent 为 null */
    @TableField(value = "refs", typeHandler = JsonbTypeHandler.class, jdbcType = JdbcType.OTHER)
    private String refs;

    /** 本次回答耗时（毫秒），仅 assistant 行有 */
    private Integer costMs;

    /** 逻辑删除标记，必须是 Integer（smallint），理由见 AgentChatSessionDO */
    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

}
