/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.stock;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 仓库 DO
 *
 * 表结构完整（creator/updater/create_time/update_time/deleted 都有），
 * 所以可以直接继承 TenantBaseDO，让框架自动填审计字段与租户号。
 *
 * 注意 isDefault 必须是 Boolean：
 * stock_warehouse.is_default 列类型是 **boolean**（早前把开关类字段统一从 smallint
 * 迁到了 boolean，见 business-schema 之后的 ALTER）。用 Integer 会报
 * "不良的类型值 int : t" —— 驱动拿到 't' 却想按 int 解析。
 */
@TableName("stock_warehouse")
@Data
@EqualsAndHashCode(callSuper = true)
public class WarehouseDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 归属门店/部门，为空表示全公司共用 */
    private Long deptId;
    private String name;
    private String address;
    /** 仓管员用户编号 */
    private Long managerId;
    /** 是否默认仓库，全租户只允许一个 true */
    private Boolean isDefault;
    /** 0 启用 1 停用 */
    private Integer status;

}
