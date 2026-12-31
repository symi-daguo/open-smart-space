/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.product;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 产品系列 DO
 */
@TableName("prd_series")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductSeriesDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 父系列编号，0 表示顶级 */
    private Long parentId;

    private String name;

    private Integer sort;

    /** 0 启用 1 停用 */
    private Integer status;

    private String remark;
}