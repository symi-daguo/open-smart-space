/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 方案交付册（多页文档）
 *
 * <p>一套方案一份册子。{@code pages} 存的是「页型 + 可编辑文案」，
 * 房间/点位/设备/场景这些数据页的正文由 {@code PlanDocService} 读取时实时装配 ——
 * 存进 JSON 的话，加一个点位就得手动改册子，人一定会忘，忘了册子就和图纸对不上。
 */
@TableName("plan_doc")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanDocDO extends TenantBaseDO {

    // 全局 id-type 是 NONE（按数据源自动适配成 AUTO/INPUT），PG 下会变成 INPUT
    // → 不显式指定就一直插 null 主键。必须写 ASSIGN_ID（雪花）
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long planId;

    /** 视觉主题键，见 PlanDocTheme */
    private String theme;

    /** 内容版本：每次保存文案 +1 */
    private Integer versionNo;

    /** 已校对到的版本号；等于 versionNo 表示这一版逐页看过了 */
    private Integer reviewedVersion;

    /**
     * 页列表 JSON，元素形如 {type, heading, subtitle, body, bullets[], quote, narration, enabled, editable}
     *
     * <p>必须带 JsonbTypeHandler：列是 jsonb，直接按 varchar 传
     * PostgreSQL 会报「column pages is of type jsonb but expression is of type character varying」。
     */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String pages;
}
