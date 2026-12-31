/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 仓库分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class WarehousePageReqVO extends PageParam {

    @Schema(description = "仓库名称（模糊）", example = "总仓")
    private String name;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

    /**
     * 部门编号：前端可传，但服务端会用 DeptScopeUtils 收束成「本部门 + 所有下级」，
     * 传范围外的值不作数。放在这里而不是让 mapper 直接读 SecurityContext，
     * 是为了保持「Mapper 只认参数」的分层，也方便测试传参。
     */
    @Schema(description = "部门编号（服务端收束，前端传值不作数）")
    private Long deptId;

}
