/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.finance;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 项目收支聚合的查询投影（**不是表映射**）
 *
 * 三个聚合查询共用这一个小对象，各取所需字段：
 *   - 汇总条：projectCount / contractAmount / receivedAmount
 *   - 未关联提示：unlinkedCount / unlinkedAmount
 * 做成一个对象而不是三个，是因为它们都是「一条 SQL 出一行数字」的形态，
 * 拆三个类只会让包里多三个各有两个字段的类。
 */
@Data
public class ProjectIeAggDTO {

    /** 满足筛选条件的项目数（COUNT(*)） */
    private Long projectCount;

    /** 合同总额（项目关联方案折后总额之和，只算方案状态 >= 3） */
    private BigDecimal contractAmount;

    /** 已回款（fin_voucher 中收入且未冲正的金额合计） */
    private BigDecimal receivedAmount;

    /** 未关联项目的收入笔数 */
    private Long unlinkedCount;

    /** 未关联项目的收入金额 */
    private BigDecimal unlinkedAmount;
}
