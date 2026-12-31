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

@Schema(description = "管理后台 - 项目验收单分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectAcceptancePageReqVO extends PageParam {

    @Schema(description = "验收单号（模糊）", example = "YS20261029")
    private String acceptanceNo;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "验收阶段名")
    private String stageName;

    @Schema(description = "状态：1 草稿 2 待确认 3 已通过 4 需整改 5 不通过 6 已作废")
    private Integer status;

    @Schema(description = "创建时间区间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
