/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 创建方案分享 Request VO")
@Data
public class PlanShareCreateReqVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "方案编号不能为空")
    private Long planId;

    @Schema(description = "1=演示(只播动画) 2=验收(允许下真机)", defaultValue = "1")
    @Min(value = 1, message = "模式只能是 1（演示）或 2（验收）")
    @Max(value = 2, message = "模式只能是 1（演示）或 2（验收）")
    private Integer mode = 1;

    /**
     * 是否允许在分享页直接控制真机
     *
     * <p><b>默认 false，且只有验收模式会真正生效</b>。客户不是业主，
     * 在微信里误点「回家模式」把人家灯打开是事故。演示模式即使传 true 也会被强制按 false 处理
     * （见 {@code PlanShareServiceImpl#create}）。
     */
    @Schema(description = "是否允许控制真机；演示模式下恒为 false", defaultValue = "false")
    /**
     * 是否允许客户操作设备
     *
     * <p>默认开。门店演示时最有说服力的就是「客户自己按一下，灯真的亮了」——
     * 默认关掉等于给客户看一张动态图。不想让客户碰真机的，创建时显式关掉。
     */
    private Boolean allowDevice = true;

    /**
     * 是否向客户展示报价
     *
     * <p>默认开：客户拿到的就是报价单，没有金额的方案等于白给。
     * 关掉则只给方案不给价（售价会被剥离，内部备注始终剥）。
     */
    private Boolean allowPrice = true;

    @Schema(description = "有效天数；0 或空表示长期有效", example = "30")
    @Min(value = 0, message = "有效天数不能为负")
    @Max(value = 3650, message = "有效天数最多 3650 天")
    private Integer expireDays;

    @Schema(description = "备注，如「发给张先生看方案」")
    private String remark;
}
