/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.finance;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 收支科目 DO
 *
 * code 就是写进 fin_voucher.income_type / expense_type 的字符串值 ——
 * 内置项的 code 直接沿用历史值（回款/预收/其他/采购/人工/材料/差旅），
 * 所以「凭证上的收支类别」与「科目字典」在存量数据上天然对得上。
 * 改成 id 关联是不行的：fin_voucher 那两列是 VARCHAR(32)，历史数据里存的是中文名，
 * 改列类型 + 数据迁移的风险远大于这里多一张查找表。
 *
 * 两级：parent_id 为空 = 一级（收入/支出），否则是二级（回款/采购…）。
 * 只做两级是有意的，Service 会拒绝「给二级科目再挂子级」。
 *
 * built_in 是 PG 的 boolean 列，Java 侧必须用 Boolean —— 用 Integer 会报
 * "不良的类型值 int : t"（仓库表 is_default 踩过同一个坑）。
 */
@TableName("fin_subject")
@Data
@EqualsAndHashCode(callSuper = true)
public class FinanceSubjectDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 科目编码，即写入 fin_voucher.income_type / expense_type 的值 */
    private String code;

    private String name;

    /** 1 收入 2 支出 */
    private Integer direction;

    /** 上级科目编号；为空表示一级科目 */
    private Long parentId;

    private Integer sort;

    /** 0 启用 1 停用 */
    private Integer status;

    /** 系统内置：不可删除，只可停用 */
    private Boolean builtIn;

}
