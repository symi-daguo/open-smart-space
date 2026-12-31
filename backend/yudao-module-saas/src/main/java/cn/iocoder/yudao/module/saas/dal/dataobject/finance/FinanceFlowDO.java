/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.finance;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 资金流水 DO
 *
 * 【这张表刻意不继承 BaseDO / TenantBaseDO】
 *
 * 不继承 BaseDO，是因为 BaseDO 带了 updater / updateTime / deleted 三个字段，
 * 而资金流水在会计原则上是**不可修改、不可删除**的原始账簿记录：
 *
 *   - 记错了怎么办？写一条反向流水「冲正」，两条都留着，账面对冲为 0。
 *   - 想删掉？没有 delete 字段，物理上也做不到。
 *
 * 所以这里只有 creator / create_time —— 记一笔是谁记的、什么时候记的，
 * 记完就再也改不了。tenant_id 手写声明，供多租户拦截器自动拼 WHERE。
 *
 * 想看某笔钱怎么来的，顺着 voucher_id 回查 fin_voucher 即可。
 */
@TableName("fin_flow")
@Data
public class FinanceFlowDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 多租户编号，由 TenantLineInnerInterceptor 自动写入，业务代码不赋值 */
    private Long tenantId;

    /** 来源凭证编号，冲正流水也指向同一张凭证 */
    private Long voucherId;

    private Long deptId;

    /** 方向：1 入账 2 出账（冲正流水取反） */
    private Integer direction;

    /** 本笔金额，永远存正数，方向由 direction 表达 */
    private BigDecimal amount;

    /** 本笔之后的部门余额：上一笔 balance_after ± amount */
    private BigDecimal balanceAfter;

    /** 关联单号（冗余凭证号，方便流水页直接看单号而不用回表） */
    private String bizNo;

    private String remark;

    /** 记账人（登录用户编号字符串） */
    private String creator;

    /** 记账时间，由应用写入（不继承 BaseDO，字段填充器不会生效） */
    private LocalDateTime createTime;
}
