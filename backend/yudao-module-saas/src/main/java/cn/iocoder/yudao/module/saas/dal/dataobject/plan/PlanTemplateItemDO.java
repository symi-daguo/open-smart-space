/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 方案模板预置项 DO（plan_template_item）
 *
 * 定位：模板列表要显示「几个房间 / 几个产品」，用它一条 GROUP BY 就够；
 * 它**不是**套用模板时的数据源 —— 套用复制的是模板方案自己的 plan_room / plan_item
 * （要保留房间结构，且要能重新算价），这张表只是那次「另存为模板」的快照。
 *
 * 继承 TenantBaseDO：租户隔离 + 逻辑删除 + 审计字段全部走框架自动填充。
 * 历史遗留的 plan_room / plan_item 没继承是特例（从属实体、无 deleted），不要照抄。
 */
@TableName("plan_template_item")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanTemplateItemDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 模板方案 id，即 plan_main.id（该行 is_template = TRUE） */
    private Long templateId;

    /** 房间名快照；NULL 表示该产品未分配到房间 */
    private String roomName;

    private Long productId;
    private Integer quantity;
    private Integer sort;
}
