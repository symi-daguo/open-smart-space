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

@Schema(description = "管理后台 - 项目巡检单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectInspectionPageReqVO extends PageParam {

    @Schema(description = "巡检单号（模糊）", example = "XJ20261029")
    private String inspectionNo;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "巡检类型：1 定期 2 专项 3 整改复检")
    private Integer type;

    @Schema(description = "状态：1 待巡检 2 已巡检 3 有整改项 4 整改完成 5 已作废")
    private Integer status;

    @Schema(description = "创建时间区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
