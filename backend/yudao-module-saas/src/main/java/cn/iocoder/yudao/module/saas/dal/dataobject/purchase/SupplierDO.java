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

/**
 * 供应商 DO
 *
 * 刻意保持轻量：名称是唯一必须有值的，其余（地址/联系人/税号/账号）都能空着。
 * 门店录入供应商时经常只有一个名字和电话，字段设成必填会逼着人填假数据。
 */
@TableName("pur_supplier")
@Data
@EqualsAndHashCode(callSuper = true)
public class SupplierDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 公司名称（同租户内唯一） */
    private String name;
    /** 公司地址 */
    private String address;
    /** 联系人 */
    private String contactName;
    private String contactPhone;
    /** 开户账号 */
    private String bankAccount;
    /** 税号 */
    private String taxNo;
    private String remark;

    /** 0 合作中 1 已停用 */
    private Integer status;
}
