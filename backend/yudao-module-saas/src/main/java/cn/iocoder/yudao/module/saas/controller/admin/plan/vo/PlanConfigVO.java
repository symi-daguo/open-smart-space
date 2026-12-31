/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.plan.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 配单配置 VO（GET 与 PUT 共用）
 *
 * 读写同一个结构是刻意的：配置页是「整张表单一起保存」，
 * 拆成两个 VO 只会让前端多维护一份映射，且容易漏字段（漏了就等于把该字段改回默认）。
 *
 * 字段含义见 PlanConfigDO 与 plan-extra-schema.sql。
 */
@Schema(description = "管理后台 - 配单配置 VO")
@Data
public class PlanConfigVO {

    @Schema(description = "安装费计算方式：1 按产品数 2 按金额比例 3 固定", example = "1")
    private Integer installFeeMode;

    @Schema(description = "安装费数值（按产品数=每台金额，0 表示沿用产品档案；按比例=百分比；固定=整单金额）")
    private BigDecimal installFeeValue;

    @Schema(description = "调试费计算方式：1 按产品数 2 按金额比例 3 固定", example = "1")
    private Integer debugFeeMode;

    @Schema(description = "调试费数值")
    private BigDecimal debugFeeValue;

    @Schema(description = "折扣开关：false 时算价忽略折扣")
    private Boolean discountEnabled;

    @Schema(description = "是否让业务员看成本：false 时非超管在方案成本里看不到成本与毛利")
    private Boolean showCostToSalesman;

    @Schema(description = "最低毛利率（%），算价结果低于它时带 warn；不传表示不预警")
    private BigDecimal minGrossRate;

    @Schema(description = "是否为系统默认值（true = 该租户还没保存过配置，当前展示的是兜底默认）",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean usingDefault;
}
