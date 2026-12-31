/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 派工单创建 / 修改 Request VO
 *
 * 创建时只描述「哪个项目的哪个阶段要派工」，派给谁由 assign 动作完成：
 * 门店常见流程是先建单（工长确认有这么个活），第二天才定人。
 */
@Schema(description = "管理后台 - 项目派工单创建/修改 Request VO")
@Data
public class ProjectDispatchSaveReqVO {

    @Schema(description = "派工单编号，修改时必填")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择项目")
    private Long projectId;

    @Schema(description = "施工阶段名，取自项目施工矩阵", requiredMode = Schema.RequiredMode.REQUIRED, example = "管线敷设")
    @NotBlank(message = "请选择施工阶段")
    private String stageName;

    @Schema(description = "阶段顺序，不传时由服务端按施工矩阵补齐")
    private Integer stageSort;

    @Schema(description = "备注")
    private String remark;


    // ==================== 第三方下单信息（派给万师傅时必填） ====================
    // thirdErrorMsg 不在这里：那是系统写失败原因用的，不该由用户填

    @Schema(description = "上门服务地址-省", example = "示例省")
    private String serviceProvince;

    @Schema(description = "上门服务地址-市", example = "示例市")
    private String serviceCity;

    @Schema(description = "上门服务地址-区/县", example = "示例区")
    private String serviceCounty;

    @Schema(description = "上门服务地址-详细", example = "大锅小区 3 栋 1801")
    private String serviceAddress;

    @Schema(description = "客户姓名", example = "演示客户")
    private String buyerName;

    @Schema(description = "客户手机号", example = "13800138000")
    private String buyerPhone;

    @Schema(description = "第三方服务类目", example = "1")
    private Integer thirdServeCategory;

    @Schema(description = "第三方服务类型", example = "6")
    private Integer thirdServeType;
}
