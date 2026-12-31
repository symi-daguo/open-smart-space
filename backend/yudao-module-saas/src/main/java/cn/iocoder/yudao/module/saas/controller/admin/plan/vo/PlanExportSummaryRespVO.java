/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 导出中心的「会导出多少条」统计
 *
 * 导出中心的三个卡片都要先显示条数：现场文档发出去之后是要打印、签字的，
 * 导一个空文件或漏了半个房间才发现，比不导出更糟。
 */
@Schema(description = "管理后台 - 方案导出统计 VO")
@Data
public class PlanExportSummaryRespVO {

    private Long planId;
    private String planNo;
    private String planName;
    private String customerName;

    @Schema(description = "点位行数（设备点位表 / 调试清单各一行）")
    private Integer itemCount;

    @Schema(description = "房间数（HA 配置按房间分组）")
    private Integer roomCount;

    @Schema(description = "涉及的产品种类数")
    private Integer productCount;

    /**
     * 产品库是否有 entity_id 之类的列
     *
     * 目前是 false：prd_product 只有 id/name/model/barcode/category_id/brand_id/unit/价格/开关，
     * 没有任何 HA 实体字段（entity_id 只存在于 iot_device，是本租户已接入的设备，和产品库不对应）。
     * 前端据此提示「HA 配置只生成分组骨架，entities 需现场填写」。
     */
    @Schema(description = "产品库是否带 HA 实体字段")
    private Boolean entityFieldAvailable;

}
