/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

/**
 * 门店预约 新增 / 修改 Request VO
 */
@Schema(description = "管理后台 - 门店预约新增/修改 Request VO")
@Data
public class CustomerAppointmentSaveReqVO {

    @Schema(description = "编号，新增时为空")
    private Long id;

    /**
     * 门店 = 数据权限锚点
     *
     * 新增时不填会落到当前登录人的部门（见 Service），不允许为空 ——
     * 没有 dept_id 的预约在列表里对任何人都不可见（DeptScopeUtils 按子树过滤）。
     */
    @Schema(description = "门店/部门编号，不填则落当前登录人部门")
    private Long deptId;

    @Schema(description = "关联客户编号，散客可空")
    private Long customerId;

    @Schema(description = "客户姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张伟")
    @NotBlank(message = "客户姓名不能为空")
    @Size(max = 64, message = "客户姓名不能超过 64 字")
    private String customerName;

    @Schema(description = "联系电话", example = "13800138000")
    @Size(max = 32, message = "联系电话不能超过 32 字")
    private String phone;

    @Schema(description = "预约时间", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "yyyy-MM-dd HH:mm:ss")
    @NotNull(message = "预约时间不能为空")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime appointTime;

    @Schema(description = "门店编号，不填则落 deptId")
    private Long storeId;

    @Schema(description = "备注", example = "要带全屋智能样板间")
    @Size(max = 512, message = "备注不能超过 512 字")
    private String remark;
}
