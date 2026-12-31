/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.customer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 门店预约 DO（表 crm_appointment）
 *
 * store_id 与 dept_id 的分工写在表注释里（sql/customer-extra-schema.sql 第三节）：
 *   dept_id  = 数据权限锚点，所有查询都按它过 DeptScopeUtils；
 *   store_id = 预约归属的门店，前端「按门店筛选」用它。
 * 当前组织模型里门店就是部门，Service 在 store_id 为空时落 dept_id。
 *
 * 继承 TenantBaseDO —— tenant_id / deleted 都由框架处理。
 */
@TableName("crm_appointment")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerAppointmentDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 数据权限锚点（三级组织：总部 / 区域 / 门店） */
    private Long deptId;

    /** 关联客户；允许为空（散客到店登记，还没建档） */
    private Long customerId;

    /**
     * 客户姓名，必填
     *
     * 冗余而不是每次 JOIN 客户表：客户改名 / 被删之后，
     * 历史预约仍要能自解释（这条预约到底是谁的）。
     */
    private String customerName;

    /** 联系电话（可空；散客可能只留姓名） */
    private String phone;

    /** 预约时间点（精确到分钟） */
    private LocalDateTime appointTime;

    /** 门店编号；为空时 Service 落 dept_id */
    private Long storeId;

    /**
     * 状态：1 待确认 2 已确认 3 已到店 4 已取消 5 爽约
     *
     * 流转只走 Service 的条件更新（UPDATE ... WHERE status = 旧值），
     * 不做「读出来判断再 updateById」—— 两个人同时点「已到店/已取消」时，
     * 后写的会把先写的覆盖掉，而且没人知道自己被覆盖了。
     */
    private Integer status;

    /** 备注（需求、到店人数、要准备的样机…） */
    private String remark;
}
