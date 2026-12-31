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

@Schema(description = "管理后台 - 下发记录分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class DispatchPageReqVO extends PageParam {

    @Schema(description = "场景编号", example = "1")
    private Long sceneId;

    @Schema(description = "HA 实例编号", example = "1")
    private Long instanceId;

    @Schema(description = "项目编号", example = "1")
    private Long projectId;

    @Schema(description = "状态：0 待下发 1 下发中 2 成功 3 部分失败 4 全部失败", example = "2")
    private Integer status;

    @Schema(description = "下发时间-起")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeBegin;

    @Schema(description = "下发时间-止")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeEnd;

}
