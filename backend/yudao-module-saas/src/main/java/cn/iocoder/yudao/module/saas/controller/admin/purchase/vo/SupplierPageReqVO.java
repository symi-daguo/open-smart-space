/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 供应商分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class SupplierPageReqVO extends PageParam {

    @Schema(description = "公司名称（模糊）", example = "智联")
    private String name;

    @Schema(description = "联系人（模糊）", example = "王")
    private String contactName;

    @Schema(description = "联系电话（模糊）", example = "138")
    private String contactPhone;

    @Schema(description = "状态：0 合作中 1 已停用", example = "0")
    private Integer status;
}
