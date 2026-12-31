/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 客户池（公海）分页 Request VO
 *
 * 只查 pool_status=2 的客户，所以这里不开放 status / ownerId 之类的筛选 ——
 * 公海里的客户没有归属人，按归属人筛没有意义。
 */
@Schema(description = "管理后台 - 客户池分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class CustomerPoolPageReqVO extends PageParam {

    @Schema(description = "关键字：客户姓名 / 联系电话 / 客户编号 / 项目名称", example = "张")
    private String keyword;

    @Schema(description = "省市区编码", example = "320105")
    private String regionCode;

    /**
     * 部门编号：由 Service 用 DeptScopeUtils 收束后回填，不直接信任前端传值
     *
     * 公海原来是全租户可见的（任何店长都能翻到别的店的公海客户），
     * 加这个字段是为了让查询能按门店过滤，而不是「前端传什么就看什么」。
     */
    @Schema(description = "部门编号（服务端收束，前端传值不作数）", example = "100")
    private Long deptId;
}
