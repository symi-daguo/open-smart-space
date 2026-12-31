/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 项目派工单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectDispatchPageReqVO extends PageParam {

    @Schema(description = "派工单号（模糊）", example = "PG20261029")
    private String dispatchNo;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "施工阶段名")
    private String stageName;

    @Schema(description = "派工对象（内部员工 userId）")
    private Long workerUserId;

    @Schema(description = "状态：1 待派单 2 已派单 3 施工中 4 已完工 5 已结算 6 已作废")
    private Integer status;

    @Schema(description = "创建时间区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
