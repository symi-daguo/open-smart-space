/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 册子页型配图 DO
 *
 * <p>按「页型」而不是「页」存：同一个页型在整个租户里只有一张图，门店换一次全套生效。
 * 按页存的话每份方案都要单独改，没人会去维护。
 *
 * @see cn.iocoder.yudao.module.saas.service.plan.PlanDocAssembler
 */
@TableName("doc_page_image")
@Data
@EqualsAndHashCode(callSuper = true)
public class DocPageImageDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 页型，取值同 PlanDocPageType 的小写（needs / scenes / delivery …） */
    private String pageType;

    private String imageUrl;
}
