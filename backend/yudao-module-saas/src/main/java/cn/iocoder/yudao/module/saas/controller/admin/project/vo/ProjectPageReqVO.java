/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 项目分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectPageReqVO extends PageParam {

    @Schema(description = "项目名称（模糊）", example = "大锅小区")
    private String name;

    @Schema(description = "项目编号（模糊）", example = "XM2026")
    private String projectNo;

    @Schema(description = "客户编号", example = "1")
    private Long customerId;

    @Schema(description = "项目经理编号", example = "1")
    private Long managerId;

    @Schema(description = "状态：1 待开工 2 施工中 3 已完成 4 已作废", example = "2")
    private Integer status;

    @Schema(description = "签约状态：1 未签约 2 待签署 3 已签约", example = "2")
    private Integer signStatus;

    @Schema(description = "部门编号", example = "100")
    private Long deptId;
}
