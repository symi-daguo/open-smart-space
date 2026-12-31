/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 售后工单新增 / 修改 Request VO
 *
 * 只收「报修现场能填的信息」。派单、接单、完成这些动作各有独立接口，
 * 不走这里 —— 一个保存接口能改状态，状态机就形同虚设。
 */
@Schema(description = "管理后台 - 售后工单新增/修改 Request VO")
@Data
public class AftersaleSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    @Schema(description = "客户编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "必须选择客户")
    private Long customerId;

    @Schema(description = "关联项目编号（可空）")
    private Long projectId;

    @Schema(description = "联系人，留空默认取客户姓名")
    private String contactName;

    @Schema(description = "联系电话，留空默认取客户电话")
    private String contactPhone;

    @Schema(description = "服务地址，留空默认取客户地址")
    private String address;

    @Schema(description = "售后类型编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "必须选择售后类型")
    private Long typeId;

    @Schema(description = "问题描述", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请填写问题描述")
    private String problemDesc;

    @Schema(description = "报修图片 URL 数组")
    private List<String> images;

    @Schema(description = "涉及产品编号（可空）")
    private Long productId;

    @Schema(description = "设备序列号/SN")
    private String sn;

    @Schema(description = "设备型号快照")
    private String deviceModel;

    @Schema(description = "安装位置（房间/点位）")
    private String installLocation;

    @Schema(description = "保修截止日（yyyy-MM-dd）")
    private LocalDate warrantyEndDate;

    @Schema(description = "是否二次上门")
    private Boolean isSecondVisit;

    @Schema(description = "紧急程度：1 普通 2 紧急", example = "1")
    private Integer urgency;

    @Schema(description = "来源：1 客户报修 2 内部创建 3 项目转售后", example = "1")
    private Integer source;

    @Schema(description = "备注")
    private String remark;

}
