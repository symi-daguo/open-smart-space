/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.project;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.saas.framework.mybatis.JsonbTypeHandler;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 施工模板 DO
 *
 * stages 是 jsonb，存「阶段 + 每个阶段的标准操作」，是整张施工矩阵的定义：
 *   [{"name":"深化设计","sort":1,"actions":["派工","开工","完工","验收","签字"]}, ...]
 *
 * 为什么用 jsonb 而不是拆 prj_template_stage 表：
 *   模板是「配置」不是「业务数据」，查询永远整体读取（一次一个模板），
 *   拆表后要多查一次 + 拼装，收益只有「按阶段统计」这种没人会用的场景。
 *   而且 jsonb 写入时会校验 JSON 合法性，脏数据进不了库。
 *
 * 兼容旧数据：种子数据里 stages 存的是纯字符串数组 ["深化设计","施工交底",...]，
 * 解析逻辑在 ProjectServiceImpl 里对两种形态都做了兼容。
 */
@TableName(value = "prj_template", autoResultMap = true)
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectTemplateDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 模板名称，如「标准智能家居施工流程」 */
    private String name;

    /** 阶段配置，JSON 字符串；必须带 typeHandler，否则 PG 会报 jsonb / varchar 类型不匹配 */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String stages;

    /** 状态：0 启用 1 停用（停用后不出现在项目表单的下拉里，已建项目不受影响） */
    private Integer status;
}
