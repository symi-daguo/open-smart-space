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
 * 产品类别 DO（两级树）
 *
 * 参考对象的 19 个类别里混入了品牌名（平头熊）和协议名（KNX），
 * 本项目重新梳理为 12 个规范类别，品牌归品牌表。
 */
@TableName("prd_category")
@Data
@EqualsAndHashCode(callSuper = true)
public class CategoryDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long parentId;
    private String name;
    private String iconUrl;

    /**
     * 设备域（同 HA 的 domain：light / switch / cover / climate / sensor …）
     *
     * <p>为什么放在类目上：库里一万多个产品只有十几个类目，类目配一次，
     * 新品录入选个类目就自动带上；给产品逐条配没人会维护。
     *
     * <p>为空表示该类目不对应可控设备（辅材、网关），点位上只作展示，不给控制面板。
     */
    private String deviceDomain;

    /** 默认点位图标（mdi:xxx），产品没单独配图标时兜底 */
    private String deviceIcon;
    private Integer sort;
    private Integer status;
}
