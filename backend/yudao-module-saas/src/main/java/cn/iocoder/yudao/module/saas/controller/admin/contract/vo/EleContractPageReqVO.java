/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.contract.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 电子合同分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class EleContractPageReqVO extends PageParam {

    @Schema(description = "关键字：合同编号或标题（模糊）")
    private String keyword;

    @Schema(description = "1 草稿 2 待签署 3 已签署 4 已作废")
    private Integer status;

    @Schema(description = "模板编号")
    private Long templateId;

    @Schema(description = "客户编号")
    private Long customerId;

    @Schema(description = "项目编号")
    private Long projectId;

    @Schema(description = "部门编号")
    private Long deptId;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
