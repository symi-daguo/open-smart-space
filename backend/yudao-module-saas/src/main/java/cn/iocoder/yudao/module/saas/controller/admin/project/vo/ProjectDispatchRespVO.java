/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 项目派工单 Response VO")
@Data
public class ProjectDispatchRespVO {

    @Schema(description = "派工单编号")
    private Long id;

    @Schema(description = "派工单号")
    private String dispatchNo;

    @Schema(description = "项目编号")
    private Long projectId;
    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "施工阶段名")
    private String stageName;
    @Schema(description = "阶段顺序")
    private Integer stageSort;

    @Schema(description = "状态：1 待派单 2 已派单 3 施工中 4 已完工 5 已结算 6 已作废")
    private Integer status;
    @Schema(description = "状态文案")
    private String statusLabel;

    @Schema(description = "派工对象类型：1 内部员工 2 外部师傅")
    private Integer workerType;
    @Schema(description = "派工对象类型文案")
    private String workerTypeLabel;

    @Schema(description = "内部员工编号")
    private Long workerUserId;
    @Schema(description = "内部员工部门")
    private Long workerDeptId;
    @Schema(description = "施工人员姓名")
    private String workerName;
    @Schema(description = "联系电话")
    private String workerPhone;

    @Schema(description = "计划开工日")
    private LocalDate planStartDate;
    @Schema(description = "计划完工日")
    private LocalDate planEndDate;
    @Schema(description = "实际开工日")
    private LocalDate actualStartDate;
    @Schema(description = "实际完工日")
    private LocalDate actualEndDate;

    @Schema(description = "工费金额")
    private BigDecimal laborFee;

    @Schema(description = "派单人编号")
    private Long assignerId;
    @Schema(description = "派单人姓名")
    private String assignerName;
    @Schema(description = "派单时间")
    private LocalDateTime assignTime;
    @Schema(description = "完工时间")
    private LocalDateTime finishTime;
    @Schema(description = "结算时间")
    private LocalDateTime settleTime;

    @Schema(description = "作废原因")
    private String cancelReason;
    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;


    // ==================== 第三方安装平台（万师傅） ====================

    @Schema(description = "来源：1=自有工人 2=万师傅 3=鲁班到家")
    private Integer source;

    @Schema(description = "第三方平台订单号")
    private String thirdOrderNo;

    @Schema(description = "第三方原始状态串")
    private String thirdStatus;

    @Schema(description = "平台指派的师傅姓名")
    private String thirdMasterName;

    @Schema(description = "平台师傅联系电话")
    private String thirdMasterPhone;

    @Schema(description = "平台费用")
    private BigDecimal thirdFee;

    @Schema(description = "最后与平台同步时间")
    private LocalDateTime thirdSyncTime;

    @Schema(description = "派单失败原因")
    private String thirdErrorMsg;

    @Schema(description = "上门服务地址-省")
    private String serviceProvince;

    @Schema(description = "上门服务地址-市")
    private String serviceCity;

    @Schema(description = "上门服务地址-区/县")
    private String serviceCounty;

    @Schema(description = "上门服务地址-详细")
    private String serviceAddress;

    @Schema(description = "客户姓名")
    private String buyerName;

    @Schema(description = "客户手机号")
    private String buyerPhone;

    @Schema(description = "服务类目")
    private Integer thirdServeCategory;

    @Schema(description = "服务类型")
    private Integer thirdServeType;
}
