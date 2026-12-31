/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stock.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 录入实盘数量 Request VO（batch）
 *
 * 一次提交整批改动而不是「一行一个请求」：
 *   一次盘点动辄几十上百行，逐行 PUT 在门店弱网下会丢一半，
 *   而且每一行都会顺手重算一次盘点单合计 —— 100 行就是 100 次全表聚合。
 *
 * 只提交改动过的行即可：没在列表里的明细保持原值，不会被清空。
 */
@Schema(description = "管理后台 - 盘点实盘数量录入 Request VO")
@Data
public class StockTakeQtySaveReqVO {

    @Schema(description = "盘点单编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "盘点单编号不能为空")
    private Long takeId;

    @Schema(description = "实盘明细（只传改动过的行）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请至少提交一行实盘数量")
    @Valid
    private List<Item> items;

    @Schema(description = "单行实盘数量")
    @Data
    public static class Item {

        @Schema(description = "盘点明细编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "盘点明细编号不能为空")
        private Long itemId;

        /**
         * 实盘数量：0 是合法值（盘了但一件不剩 → 盘亏），
         * 所以只校验「非空 + 非负」，不能像入库那样用 @Min(1)。
         */
        @Schema(description = "实盘数量，0 表示盘了但一件不剩", requiredMode = Schema.RequiredMode.REQUIRED, example = "8")
        @NotNull(message = "实盘数量不能为空")
        @Min(value = 0, message = "实盘数量不能为负数")
        private Integer actualQty;

        @Schema(description = "行备注（差异原因，例如「破损报废」）")
        private String remark;

    }

}
