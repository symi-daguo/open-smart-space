/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 派工动作 Request VO：指定人 + 计划日期 + 工费
 *
 * 内部员工和外部师傅共用一个入参，用 workerType 区分：
 *   1 内部员工 → 必须给 workerUserId（可追责到人、可关联排班）
 *   2 外部师傅 → 必须给 workerName + workerPhone（没有系统账号）
 * 服务端按类型分别校验，缺什么报什么，不要笼统地说「参数不全」。
 */
@Schema(description = "管理后台 - 项目派工指派 Request VO")
@Data
public class ProjectDispatchAssignReqVO {

    @Schema(description = "派工单编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "派工单编号不能为空")
    private Long id;

    @Schema(description = "派工对象类型：1 内部员工 2 外部师傅", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "请选择派工对象类型")
    @Min(value = 1, message = "派工对象类型只能是 1 内部员工 / 2 外部师傅")
    @Max(value = 2, message = "派工对象类型只能是 1 内部员工 / 2 外部师傅")
    private Integer workerType;

    @Schema(description = "内部员工编号，workerType=1 时必填")
    private Long workerUserId;

    @Schema(description = "内部员工所属部门，不传时由服务端按用户补齐")
    private Long workerDeptId;

    @Schema(description = "施工人员姓名，workerType=2 时必填")
    private String workerName;

    @Schema(description = "联系电话，workerType=2 时必填")
    private String workerPhone;

    @Schema(description = "计划开工日")
    private LocalDate planStartDate;

    @Schema(description = "计划完工日")
    private LocalDate planEndDate;

    @Schema(description = "工费金额", example = "1800.00")
    private BigDecimal laborFee;

    @Schema(description = "备注")
    private String remark;

}
