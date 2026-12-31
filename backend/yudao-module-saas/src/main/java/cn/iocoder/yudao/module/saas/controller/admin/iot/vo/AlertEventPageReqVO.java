/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 告警事件分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class AlertEventPageReqVO extends PageParam {

    @Schema(description = "规则编号", example = "1")
    private Long ruleId;

    @Schema(description = "对象类型：1 实例 2 设备", example = "2")
    private Integer objectType;

    @Schema(description = "对象编号", example = "1")
    private Long objectId;

    @Schema(description = "对象名（模糊）", example = "客厅")
    private String objectName;

    @Schema(description = "级别：1 提醒 2 警告 3 严重", example = "3")
    private Integer level;

    @Schema(description = "通知状态：0 无需通知 1 已发送 2 未配置 3 发送失败", example = "1")
    private Integer notifyStatus;

    @Schema(description = "发生时间-起")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeBegin;

    @Schema(description = "发生时间-止")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeEnd;

}
