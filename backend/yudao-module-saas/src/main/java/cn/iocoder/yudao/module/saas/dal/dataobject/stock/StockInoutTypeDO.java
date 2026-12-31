/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.stock;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 出入库类型字典 DO
 *
 * code 直接写进 stock_flow.biz_type，是「流水 → 类型名」的唯一纽带：
 *   - 内置 4 种（IN/OUT/TRANSFER/PICKOUT）由 SQL 预置，built_in = TRUE，只可停用不可删除；
 *   - 自定义类型由门店维护，一样可以停用；删之前会检查有没有流水在用。
 *
 * direction 是 smallint（不是 boolean）：1 入 / 2 出，与 stock_flow.direction 同口径。
 * built_in 是 PG 的 boolean 列，Java 侧必须用 Boolean —— 用 Integer 会报
 * "不良的类型值 int : t"（仓库表 is_default 踩过同一个坑）。
 */
@TableName("stock_inout_type")
@Data
@EqualsAndHashCode(callSuper = true)
public class StockInoutTypeDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 类型编码，与 stock_flow.biz_type 一一对应，例如 IN / OUT / TRANSFER / PICKOUT */
    private String code;

    private String name;

    /** 1 入 2 出（仅用于分组展示，不参与库存计算） */
    private Integer direction;

    /** 系统内置：不可删除，只可停用 */
    private Boolean builtIn;

    private Integer sort;

    /** 0 启用 1 停用 */
    private Integer status;

}
