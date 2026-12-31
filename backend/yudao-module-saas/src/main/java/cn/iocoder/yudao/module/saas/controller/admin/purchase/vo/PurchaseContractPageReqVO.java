/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 采购合同分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PurchaseContractPageReqVO extends PageParam {

    @Schema(description = "合同号（模糊）", example = "HT20261029")
    private String contractNo;

    @Schema(description = "供应商编号")
    private Long supplierId;

    @Schema(description = "状态：1 草稿 2 生效 3 已完结 4 已终止")
    private Integer status;

    @Schema(description = "创建时间-起")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeBegin;

    @Schema(description = "创建时间-止")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime createTimeEnd;

    /**
     * 部门编号：Service 用 DeptScopeUtils 收束后回填，前端传值不作数。
     * 合同表有 dept_id（可为空），历史数据 dept_id 为空的行靠 DeptScopeUtils 的
     * 「dataDeptId 为空即放行」策略兜底，不会因为新加条件而集体消失。
     */
    @Schema(description = "部门编号（服务端收束，前端传值不作数）")
    private Long deptId;

}
