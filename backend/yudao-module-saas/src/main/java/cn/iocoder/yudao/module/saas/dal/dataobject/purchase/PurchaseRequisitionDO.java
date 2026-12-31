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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 要货单 DO
 *
 * 必须先有 DO 才有租户隔离：租户拦截器靠实体类判断要不要给 SQL 拼 tenant_id，
 * 用原生 SQL 查一张没有 DO 的表，会安静地跨租户读到别家的单据。
 *
 * 状态机（Service 强校验）：
 *   1 草稿 → 2 待审批 → 3 已通过 / 4 已驳回
 *   3 已通过 → 5 已转采购（终态，一张要货单只转一次，否则同一批需求会被采购两遍）
 *
 * 与采购单的关系：{@code convertedOrderNo} 是单向指针，采购单侧另有 source_no 回指，
 * 两边都能查，但只有要货单这侧是「唯一转单凭据」。
 */
@TableName("pur_requisition")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseRequisitionDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long deptId;

    /** 要货单号：YL + yyyyMMdd + 4 位当日序号，系统生成 */
    private String reqNo;

    private Long projectId;
    /** 冗余项目名：项目改名或不可见时，历史单据仍要能自解释 */
    private String projectName;

    /** 供应商，可空；转采购单时必填 */
    private Long supplierId;

    /** 需求日期（现场希望什么时候到货） */
    private LocalDate requireDate;

    /** 申请人 */
    private Long applicantId;

    /** 1 草稿 2 待审批 3 已通过 4 已驳回 5 已转采购 */
    private Integer status;

    private Long approverId;
    private LocalDateTime approveTime;
    private String approveOpinion;

    /** 转单后生成的采购单号 */
    private String convertedOrderNo;
    private LocalDateTime convertedTime;

    private String remark;

}
