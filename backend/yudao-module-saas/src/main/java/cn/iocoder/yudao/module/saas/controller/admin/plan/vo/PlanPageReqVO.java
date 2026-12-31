/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 方案分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanPageReqVO extends PageParam {

    @Schema(description = "方案名称（模糊）")
    private String name;
    @Schema(description = "项目名称（模糊）")
    private String projectName;
    @Schema(description = "方案编号（模糊）")
    private String planNo;
    @Schema(description = "客户编号")
    private Long customerId;
    @Schema(description = "状态")
    private Integer status;
    @Schema(description = "部门编号")
    private Long deptId;
}
