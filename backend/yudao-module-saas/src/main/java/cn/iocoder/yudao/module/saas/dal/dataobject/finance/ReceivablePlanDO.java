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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 应收台账 DO（合同/项目收款节点计划）
 *
 * 一行 = 一个收款节点（定金 / 进度款 / 尾款 / 其他）：应收多少、已收多少、
 * 应收日期、当前收款状态。收款登记只累加 {@link #receivedAmount}，不另写流水表；
 * 逾期天数、未收余额、账龄桶都由 Service 在读取时派生，不落库。
 *
 * 金额用 BigDecimal，数据库 numeric(12,2)，绝不用 double。
 */
@TableName("fin_receivable_plan")
@Data
@EqualsAndHashCode(callSuper = true)
public class ReceivablePlanDO extends TenantBaseDO {

    /** 编号，雪花算法生成 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 部门编号（三级组织：总部 / 区域 / 门店） */
    private Long deptId;

    /** 关联客户编号（可空，不跨模块校验） */
    private Long customerId;

    /** 关联项目编号（可空，不跨模块校验） */
    private Long projectId;

    /** 关联合同编号（可空） */
    private Long contractId;

    /** 收款节点：deposit 定金 / progress 进度款 / final 尾款 / other 其他 */
    private String stage;

    /** 应收节点名称 */
    private String planName;

    /** 应收金额，必须 > 0，最多两位小数 */
    private BigDecimal amount;

    /** 已收金额，初始 0，收款登记时累加 */
    private BigDecimal receivedAmount;

    /** 应收日期（账龄与逾期计算基准），可空 */
    private LocalDate dueDate;

    /** 最近一次收款时间（业务时间，不是 create_time） */
    private LocalDateTime receiveTime;

    /** 状态：1 待收 2 部分收款 3 已收清 4 已取消 */
    private Integer status;

    private String remark;
}
