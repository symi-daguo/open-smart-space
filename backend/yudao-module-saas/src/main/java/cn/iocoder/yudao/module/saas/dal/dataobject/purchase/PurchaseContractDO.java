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
import java.time.LocalDate;

/**
 * 采购合同 DO
 *
 * 状态机：1 草稿 → 2 生效 → 3 已完结 / 4 已终止；1 草稿也可直接终止（签不下来）。
 *
 * amount 是额度上限，usedAmount 是已关联采购单金额合计（不含已取消的采购单）。
 * usedAmount 是冗余字段，每次关联/解绑/取消采购单后由 Service 重算 ——
 * 列表页要显示「已用 / 总额」，每行都去聚合 pur_order 会让一页变成 20 个子查询。
 *
 * 关联关系挂在采购单那侧（pur_order.contract_id），因为一张合同对多张采购单，
 * 多的一方存外键；合同这侧不存 id 列表。
 */
@TableName("pur_contract")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseContractDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long deptId;

    /** 合同号：HT + yyyyMMdd + 4 位当日序号 */
    private String contractNo;

    private Long supplierId;

    /** 合同金额（额度上限） */
    private BigDecimal amount;
    /** 已关联采购单金额合计，Service 重算 */
    private BigDecimal usedAmount;

    private LocalDate signDate;
    private LocalDate validFrom;
    private LocalDate validTo;

    /** 附件地址（对象存储 URL 或相对路径） */
    private String attachmentUrl;

    /** 1 草稿 2 生效 3 已完结 4 已终止 */
    private Integer status;

    private String remark;

}
