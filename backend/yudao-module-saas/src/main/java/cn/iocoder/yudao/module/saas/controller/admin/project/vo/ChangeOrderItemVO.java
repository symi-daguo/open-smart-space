/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 变更明细项 VO
 *
 * 一行对应变更清单里的一件设备 / 一项服务：增项记录新型号与金额，
 * 换品牌同时保留原型号与新型号便于比对，减项记录减少的数量与金额。
 */
@Schema(description = "管理后台 - 项目变更单明细项")
@Data
public class ChangeOrderItemVO {

    @Schema(description = "名称", example = "智能窗帘电机")
    private String name;

    @Schema(description = "原型号（换品牌 / 减项时填写）")
    private String oldModel;

    @Schema(description = "新型号（增项 / 换品牌时填写）")
    private String newModel;

    @Schema(description = "数量")
    private BigDecimal qty;

    @Schema(description = "单行金额（减项可为负）")
    private BigDecimal amount;

    @Schema(description = "备注")
    private String remark;

}
