/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 告警规则新增 / 修改 Request VO
 *
 * 校验分两层：
 *   - 注解层只管「必填与长度」（name / type / notifyChannel）；
 *   - 「type=3 必须填 operator + threshold」「type=1/2 不需要 threshold」
 *     这类跨字段规则在 Service 里做 —— 注解做不到，硬做要写自定义校验器，不划算。
 */
@Schema(description = "管理后台 - 告警规则新增/修改 Request VO")
@Data
public class AlertRuleSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "规则名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "客厅温度过高")
    @NotEmpty(message = "规则名称不能为空")
    @Size(max = 64, message = "规则名称不能超过 64 字")
    private String name;

    @Schema(description = "类型：1 实例离线 2 设备离线 3 设备数值阈值",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    @NotNull(message = "告警类型不能为空")
    private Integer type;

    @Schema(description = "监控对象：type=1 为实例编号，type=2/3 为设备编号；空表示全部", example = "1")
    private Long targetId;

    @Schema(description = "比较符，type=3 必填：gt / gte / lt / lte / eq", example = "gte")
    private String operator;

    @Schema(description = "阈值，type=3 必填", example = "30")
    private BigDecimal threshold;

    @Schema(description = "事件级别：1 提醒 2 警告 3 严重，默认 2", example = "2")
    @Min(value = 1, message = "级别只能是 1 / 2 / 3")
    @Max(value = 3, message = "级别只能是 1 / 2 / 3")
    private Integer level;

    @Schema(description = "是否启用，默认 true", example = "true")
    private Boolean enabled;

    @Schema(description = "通知渠道：1 群机器人 Webhook，默认 1", example = "1")
    private Integer notifyChannel;

    @Schema(description = "备注")
    @Size(max = 512, message = "备注不能超过 512 字")
    private String remark;

}
