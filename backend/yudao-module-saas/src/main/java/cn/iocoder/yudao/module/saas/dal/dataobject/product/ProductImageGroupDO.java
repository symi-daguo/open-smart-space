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
 * 产品图片分组 DO（原系统的「产品组」）
 *
 * 为什么自己一张表，不复用 prd_category：
 *   类别是「这个产品是什么」（开关 / 灯带），分组是「这张图给谁看」
 *   （智能照明场景图 / 开关面板参数图）。同一个产品可以同时属于两个不同的图片组，
 *   塞进类别表会把选品用的分类树和图片管理的目录树搅在一起。
 *
 * 层级：只支持两级（parentId = 0 为顶级）。客户原系统就是两级，
 * 再深一层在左树里就要滚动，实际没人用。
 */
@TableName("prd_image_group")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductImageGroupDO extends TenantBaseDO {

    /** 顶级分组的 parentId，与 prd_category 的约定保持一致 */
    public static final long ROOT_PARENT_ID = 0L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    /** 父分组 id，0 表示顶级 */
    private Long parentId;
    /** 同级排序，小的在前 */
    private Integer sort;
    private String remark;
}
