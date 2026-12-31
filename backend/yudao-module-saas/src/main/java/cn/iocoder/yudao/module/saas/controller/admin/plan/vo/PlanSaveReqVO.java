/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 方案新增 / 修改 Request VO
 *
 * 一次提交「方案 + 房间 + 明细」三层结构，后端统一算价。
 * 明细通过 roomIndex 引用房间（房间是新建的，前端还没有 id）。
 */
@Schema(description = "管理后台 - 方案新增/修改 Request VO")
@Data
public class PlanSaveReqVO {

    @Schema(description = "编号，修改时必填")
    private Long id;

    /**
     * 归属部门
     *
     * 不传时由后端按登录用户的部门补（见 PlanService#resolveDeptId），
     * 所以这里不能加 @NotNull —— 前端本来就不该知道、也不该决定这个值。
     * 之前前端写死 101，所有方案都挂在同一个部门下，按门店筛选方案直接失效。
     */
    @Schema(description = "部门编号，不传时取登录用户所在部门")
    private Long deptId;

    @Schema(description = "客户编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "客户不能为空")
    private Long customerId;

    @Schema(description = "项目名称")
    private String projectName;

    @Schema(description = "方案名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "大锅小区三居全屋智能方案")
    @NotEmpty(message = "方案名称不能为空")
    private String name;

    @Schema(description = "方案说明")
    private String description;

    @Schema(description = "状态：1 草稿 2 待签单 3 已签约 4 施工中 5 已完工", example = "1")
    private Integer status;

    @Schema(description = "折扣率，0.85 表示 8.5 折", example = "0.85")
    private BigDecimal discount;

    @Schema(description = "是否模板")
    private Boolean isTemplate;

    @Schema(description = "房间列表")
    private List<Room> rooms;

    @Schema(description = "产品明细")
    @Valid
    private List<Item> items;

    /** 房间 */
    @Data
    public static class Room {
        @Schema(description = "房间名", example = "客厅")
        private String name;
        @Schema(description = "排序")
        private Integer sort;
    }

    /** 产品明细 */
    @Data
    public static class Item {
        @Schema(description = "房间下标（引用 rooms 数组位置），-1 表示未分配到房间", example = "0")
        private Integer roomIndex;
        @Schema(description = "产品编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "明细必须选产品")
        private Long productId;
        @Schema(description = "数量", example = "2")
        // 不传按 1 处理（数量不是必填），但 0 和负数必须报错。
        // 原来 Service 里是 `quantity == null || quantity < 1 ? 1 : quantity` 静默兜底，
        // 用户填 -5 接口返回成功、库里落 1，界面上看不出被改过 ——
        // 做报价时以为自己录了 0 套（或填错想撤），结果方案里始终有这一项。
        @Min(value = 1, message = "数量至少为 1")
        private Integer quantity;
        @Schema(description = "是否赠送")
        private Boolean isGift;
        @Schema(description = "备注")
        private String remark;
    }
}
