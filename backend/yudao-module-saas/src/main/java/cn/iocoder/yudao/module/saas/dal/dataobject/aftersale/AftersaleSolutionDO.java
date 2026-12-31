/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.aftersale;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 售后解决方式 DO
 *
 * 与类型分开的理由：类型回答「坏在哪」，解决方式回答「怎么处理的」。
 * 两者是多对多关系（漏水可能上门维修，也可能远程指导关阀门），合成一个字段就丢了信息。
 */
@TableName("crm_aftersale_solution")
@Data
@EqualsAndHashCode(callSuper = true)
public class AftersaleSolutionDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String name;
    private Integer sort;
    /** 0 启用 1 停用 */
    private Integer status;

}
