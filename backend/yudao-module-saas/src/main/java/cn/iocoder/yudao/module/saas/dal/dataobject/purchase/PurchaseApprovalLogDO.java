/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.purchase;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 审批留痕 DO
 *
 * 要货单、采购单、合同共用一张表：三者的审批动作相同（提交/通过/驳回），
 * 拆表只会让「这个人审过哪些单」要多查几次 UNION。
 *
 * docNo 冗余存单号：单据被逻辑删除后，日志仍要能看懂「这是在说哪张单」——
 * 只留 docId 的话，日志页会变成一屏雪花号。
 *
 * amountBefore / amountAfter 只在 action=7（合同金额变更）时使用，
 * 记录改动前后额度，金额是否越界事后能复盘。
 */
@TableName("pur_approval_log")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseApprovalLogDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 1 要货单 2 采购单 3 合同 */
    private Integer docType;
    private Long docId;
    private String docNo;

    /** 1 提交 2 通过 3 驳回 4 转采购 5 入库 6 作废 7 金额变更 8 生效 9 完结 10 终止 11 关联采购单 */
    private Integer action;

    private Long operatorId;
    private String opinion;

    private BigDecimal amountBefore;
    private BigDecimal amountAfter;

}
