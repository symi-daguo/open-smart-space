/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 一键下单 Request VO（销售单 / 项目出货单 共用）
 *
 * 字段都按「前端一次选完再提交」的形态设计：方案 + 仓库 + 勾选的点位。
 * 只有销售单才用到的字段（projectId）在销售单接口里被忽略，
 * 不拆两个几乎一样的 VO 是为了让前端只维护一份表单模型。
 */
@Schema(description = "管理后台 - 方案一键下单 Request VO")
@Data
public class PlanConvertReqVO {

    @Schema(description = "方案编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择方案")
    private Long planId;

    @Schema(description = "出库仓库编号（销售单与出货单都必填）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择出库仓库")
    private Long warehouseId;

    @Schema(description = "项目编号：仅项目出货单使用。为空时自动取方案已关联的项目")
    private Long projectId;

    /**
     * 勾选的点位（plan_item.id）。为空表示整单全部下单。
     *
     * 为什么要这个字段：一个方案 80 个点位，客户这次只先要一楼的，
     * 逼人下整单再去删单，等于把「少下一半货」变成一次手工操作事故。
     */
    @Schema(description = "要下单的明细 id 列表，为空表示全部")
    private List<Long> itemIds;

    @Schema(description = "领用人姓名（仅项目出货单使用）")
    private String receiverName;

}
