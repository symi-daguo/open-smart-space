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

import java.math.BigDecimal;

/**
 * 方案材料明细 DO（plan_material）
 *
 * 一条 = 某方案用了某种材料多少。金额（amount）是冗余列，
 * 由 Service 按 quantity × unitPrice 算好落库 —— 汇总时一条 SUM 就够，不用逐行乘。
 *
 * 这张表**不影响 plan_main.final_amount**：辅材单独算，报价单需要时调
 * GET /saas/plan/material/summary 取小计。理由见 plan-extra-schema.sql 文件头。
 *
 * quantity 用 BigDecimal：线缆按米算，3.5 米是常态，用 Integer 会被迫四舍五入。
 */
@TableName("plan_material")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanMaterialDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long planId;
    private Long materialId;

    /** 数量，允许小数（线缆按米） */
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    /** 小计 = quantity × unitPrice，服务端计算 */
    private BigDecimal amount;

    private String remark;
}
