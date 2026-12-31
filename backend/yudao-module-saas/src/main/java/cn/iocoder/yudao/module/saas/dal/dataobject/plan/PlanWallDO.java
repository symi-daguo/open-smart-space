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

import java.math.BigDecimal;

/**
 * 墙段
 *
 * 两端点 + 材质。这份几何同时服务两件事，不各存一份（各存必然漂移）：
 *   ① 光照遮挡：门开着那段不算遮挡，光透过去
 *   ② WiFi 热力图：按材质 + 频段查衰减
 */
@TableName("plan_wall")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanWallDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long planId;

    private Long floorplanId;

    private BigDecimal x1;
    private BigDecimal y1;
    private BigDecimal x2;
    private BigDecimal y2;

    @Schema(description = "1 内墙 / 2 外墙 / 3 承重墙 / 4 隔断")
    private Integer wallType;

    @Schema(description = "材质键：drywall/brick/concrete/rc/glass/low_e/wood_door/metal_door")
    private String material;

    @Schema(description = "画布显示厚度（px）")
    private Integer thicknessPx;

    @Schema(description = "真实厚度（米），可选")
    private BigDecimal realThicknessM;

    /**
     * 墙体颜色 #RRGGBB
     *
     * 空串 = 跟随材质建议色（不是 NULL：updateById 会跳过 null，
     * 「把自定义颜色清回材质色」这个动作就永远写不进库）。
     */
    private String color;

    /** 不透明度 0~1：半透明便于看穿到内部与下层 */
    private BigDecimal opacity;

    /** 3D 矮墙高度（米）；2D 平面图不用，等轴测视图挤墙体时用它 */
    private BigDecimal heightM;

    private Integer sort;

}
