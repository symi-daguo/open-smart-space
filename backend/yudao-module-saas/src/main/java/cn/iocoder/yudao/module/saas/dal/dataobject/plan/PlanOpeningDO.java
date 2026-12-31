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
 * 墙上的开口（门 / 窗 / 洞）
 *
 * 门开合状态优先读绑定的门磁（device_id），离线或未绑时用 manual_state。
 * 这条规则只写一遍，光照和信号都调它。
 */
@TableName("plan_opening")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanOpeningDO extends TenantBaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long planId;

    private Long wallId;

    @Schema(description = "1 门 / 2 窗 / 3 洞")
    private Integer openingType;

    /**
     * 开口中心在墙段上的位置 0~1。
     *
     * 刻意用比例而不是绝对坐标：户型图重画或墙被加长时，
     * 绝对坐标会跑到墙外面去，比例位置能跟着墙走。
     */
    private BigDecimal offsetRatio;

    private Integer widthPx;

    private String material;

    @Schema(description = "绑定的门磁/窗磁（iot_device.id）")
    private Long deviceId;

    @Schema(description = "手动开合：0 关 / 1 开")
    private Integer manualState;

    private BigDecimal heightM;

    private Integer sort;

}
