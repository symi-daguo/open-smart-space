/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.customer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.JdbcType;

/**
 * 客户问答归档 DO（crm_qa_archive）
 *
 * <p>把站内 AI 助手、外部 Agent（MCP）与手工登记的问答沉淀到客户 / 项目 / 接待下，
 * 让项目负责人和门店长期可见、可溯源。
 *
 * <p>refs 列是 jsonb，必须带 {@link JsonbTypeHandler} 且类上加 autoResultMap，
 * 否则写入会报 jsonb 类型不匹配、读取拿不到内容（同 AgentChatMessageDO 的说明）。
 */
@TableName(value = "crm_qa_archive", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class QaArchiveDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 关联客户编号（必填其一：客户或项目） */
    private Long customerId;

    /** 关联项目编号（可选） */
    private Long projectId;

    /** 关联接待登记编号（可选，来自接待转写/复盘） */
    private Long receptionId;

    /** 所属门店（数据范围收束依据） */
    private Long deptId;

    /** 来源：chat=站内助手，mcp=外部 Agent，manual=手工登记 */
    private String source;

    /** 站内助手会话编号（source=chat 时有值） */
    private Long sessionId;

    /** 问题原文 */
    private String question;

    /** 回答原文 */
    private String answer;

    /** 引用来源 JSON 数组 [{title,content,score}] */
    @TableField(value = "refs", typeHandler = JsonbTypeHandler.class, jdbcType = JdbcType.OTHER)
    private String refs;

    /** 归档创建人用户编号（MCP 为机器人账号） */
    private Long creatorId;
}