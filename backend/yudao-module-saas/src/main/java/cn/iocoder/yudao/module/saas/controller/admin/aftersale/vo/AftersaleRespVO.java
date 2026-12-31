/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 售后工单 Response VO")
@Data
public class AftersaleRespVO {

    private Long id;
    private String ticketNo;

    private Long customerId;
    /** 客户姓名（联表填充，列表页不用再点进去看是谁家的） */
    private String customerName;
    /** 该工单的客户已被删除：customerName 仍会返回（历史留痕），前端应标注出来 */
    private Boolean customerDeleted;
    private Long projectId;

    private String contactName;
    private String contactPhone;
    private String address;

    private Long typeId;
    private String typeName;

    private String problemDesc;
    private List<String> images;

    private Integer status;
    private Integer urgency;

    private Long assignUserId;
    /** 处理人昵称（联表填充） */
    private String assignUserName;
    private LocalDateTime assignTime;
    private LocalDateTime acceptTime;
    private LocalDateTime arriveTime;
    private LocalDateTime finishTime;
    private LocalDateTime closeTime;

    private Long solutionId;
    private String solutionName;
    private String solutionDesc;

    private BigDecimal costAmount;
    private BigDecimal feeAmount;
    private Boolean isFree;

    private Long productId;
    private String sn;
    private String deviceModel;
    private String installLocation;
    private LocalDate warrantyEndDate;
    private Boolean isSecondVisit;

    private Integer source;
    private String remark;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

}
