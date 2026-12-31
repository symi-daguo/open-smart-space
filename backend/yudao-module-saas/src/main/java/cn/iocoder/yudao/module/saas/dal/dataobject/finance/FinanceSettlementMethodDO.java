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
 * 结算方式 DO
 *
 * code 必须是**数字字符串**：fin_voucher.pay_method 是 SMALLINT，
 * 而 code 就是写进这一列的值（历史值 1 现金 / 2 银行 / 3 微信 / 4 支付宝 / 5 承兑）。
 * 换成 'CASH' 这种编码要先改列类型 + 迁移存量数据，本次不做，
 * 换来的是「老凭证仍然读得出中文名」。
 *
 * is_default 是 boolean 列，Java 侧用 Boolean；库里还有一条部分唯一索引
 * uk_fin_settlement_default 兜「一个租户只能有一个默认」。
 */
@TableName("fin_settlement_method")
@Data
@EqualsAndHashCode(callSuper = true)
public class FinanceSettlementMethodDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 结算方式编码（数字字符串），即写入 fin_voucher.pay_method 的值 */
    private String code;

    private String name;

    /** 是否默认：新凭证的「收付方式」初始值取它 */
    private Boolean isDefault;

    private Integer sort;

    /** 0 启用 1 停用 */
    private Integer status;

}
