/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.iot;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 场景模板 DO（配方）
 *
 * <b>为什么模板和场景分两层</b>
 *   模板是「行业标配的那 10 套动作」，场景是「这个项目实际要执行的那一份」。
 *   合成一张表会有两个问题：租户还没建项目时预置的场景全是「未绑定实体」看着像坏了；
 *   改一次模板要把所有租户的副本一起 UPDATE。
 *
 * <b>tenant_id 的双重语义</b>
 *   = 0 → 平台级模板，全租户可读、不可改（升级时由 SQL 覆盖）
 *   &gt; 0 → 租户自建，只有本租户可见
 *   所以查询不能只靠租户拦截器自动加条件，必须显式写 {@code (tenant_id = 0 OR tenant_id = 当前)}，
 *   见 {@code SceneTemplateServiceImpl#listTemplates}。
 *
 * <b>actions_json 的结构</b>
 *   与 {@code iot_scene.definition.actions} 同构，唯一区别是把 {@code entityId}
 *   换成 {@code room} 选择器（{@code "*"} = 全屋该类设备；{@code "客厅"} = 该房间第一台）。
 *   应用时由后端解析成真实 entityId —— 模板里不该出现任何具体实体名，
 *   否则换一个项目就全废了。
 */
@TableName(value = "iot_scene_template", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class SceneTemplateDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 稳定标识，如 arrive_home；同租户内唯一（uk_iot_scene_template_code） */
    private String code;

    private String name;

    /** 分类：life 生活 / security 安防 / energy 节能 */
    private String category;

    private String description;

    /** 图标（iconify 名，如 mdi:home-import-outline） */
    private String iconKey;

    /** 动作配方，JSON 字符串，见类注释 */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String actionsJson;

    private Integer sort;

    private Boolean enabled;

}
