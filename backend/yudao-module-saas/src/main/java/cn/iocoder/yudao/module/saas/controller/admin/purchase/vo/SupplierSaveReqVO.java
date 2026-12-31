/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.purchase.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 供应商新增/修改 Request VO")
@Data
public class SupplierSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "公司名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "示例智能科技有限公司")
    @NotEmpty(message = "供应商名称不能为空")
    @Size(max = 128, message = "供应商名称不能超过 128 字")
    private String name;

    @Schema(description = "公司地址")
    @Size(max = 256, message = "公司地址不能超过 256 字")
    private String address;

    @Schema(description = "联系人", example = "王工")
    private String contactName;

    @Schema(description = "联系电话", example = "13800138000")
    private String contactPhone;

    @Schema(description = "开户账号")
    private String bankAccount;

    @Schema(description = "税号")
    private String taxNo;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "状态：0 合作中 1 已停用", example = "0")
    private Integer status;
}
