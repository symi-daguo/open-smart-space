/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.dataobject.plan;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 户型图风格变体
 *
 * 同一张底图的多种呈现。生成结果落成独立文件（不覆盖原图），
 * 应用某个风格只是把 floorplan.image_url 指向它 —— 原图永远留着，随时能切回来。
 */
@TableName("plan_floorplan_variant")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanFloorplanVariantDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long planId;

    private Long floorplanId;

    @Schema(description = "blueprint / sketch / warm / dark / ai:<模型名>")
    private String style;

    private String name;

    private String imageUrl;

    private Integer imageWidth;

    private Integer imageHeight;

    @Schema(description = "builtin 服务端滤镜 / ai 外部生图")
    private String source;

}
