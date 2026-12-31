/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.finance.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 应收台账分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ReceivablePlanPageReqVO extends PageParam {

    @Schema(description = "关联项目编号")
    private Long projectId;

    @Schema(description = "关联客户编号")
    private Long customerId;

    @Schema(description = "状态：1 待收 2 部分收款 3 已收清 4 已取消")
    private Integer status;

    @Schema(description = "收款节点：deposit 定金 / progress 进度款 / final 尾款 / other 其他")
    private String stage;

    @Schema(description = "节点名称（模糊）")
    private String keyword;

    @Schema(description = "仅看逾期", example = "false")
    private Boolean overdueOnly;

    @Schema(description = "部门编号（前端筛选可空）")
    private Long deptId;
}
