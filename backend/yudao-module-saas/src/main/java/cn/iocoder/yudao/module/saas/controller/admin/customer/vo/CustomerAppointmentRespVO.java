/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 门店预约 Response VO
 */
@Schema(description = "管理后台 - 门店预约 Response VO")
@Data
public class CustomerAppointmentRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "门店/部门编号")
    private Long deptId;

    @Schema(description = "关联客户编号")
    private Long customerId;

    @Schema(description = "客户姓名")
    private String customerName;

    @Schema(description = "联系电话")
    private String phone;

    @Schema(description = "预约时间")
    private LocalDateTime appointTime;

    @Schema(description = "门店编号")
    private Long storeId;

    @Schema(description = "状态：1 待确认 2 已确认 3 已到店 4 已取消 5 爽约")
    private Integer status;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建人（账号 id 字符串，前端展示前会换成昵称）")
    private String creator;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
