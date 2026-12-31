/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 产品导入执行 Response VO")
@Data
public class ProductImportExecuteRespVO {

    @Schema(description = "新增条数", example = "11000")
    private Integer inserted = 0;

    @Schema(description = "更新条数（命中幂等键且 updateExisting=true）", example = "1080")
    private Integer updated = 0;

    @Schema(description = "跳过条数（命中幂等键但 updateExisting=false）", example = "0")
    private Integer skipped = 0;

    @Schema(description = "失败条数", example = "22")
    private Integer failed = 0;

    @Schema(description = "合并重复行时减少的行数；未勾选合并时恒为 0", example = "91")
    private Integer mergedRows = 0;

    @Schema(description = "失败明细，最多前 100 条")
    private List<FailedRow> failedDetails = new ArrayList<>();

    @Schema(description = "批次总数与失败批次号，便于判断要不要重跑", example = "24")
    private Integer batchCount = 0;

    @Schema(description = "失败的批次下标（从 1 开始），空表示全部成功")
    private List<Integer> failedBatches = new ArrayList<>();

    @Schema(description = "耗时（毫秒）", example = "8200")
    private Long costMs;

    @Schema(description = "提示：例如自动创建了多少个类别/品牌")
    private List<String> tips = new ArrayList<>();

    public void addFailure(int rowNo, String reason) {
        failed++;
        if (failedDetails.size() < 100) {
            failedDetails.add(new FailedRow(rowNo, reason));
        }
    }

    @Data
    public static class FailedRow {
        @Schema(description = "Excel 行号", example = "15")
        private Integer row;
        @Schema(description = "原因", example = "产品名称不能为空")
        private String reason;

        public FailedRow() {
        }

        public FailedRow(Integer row, String reason) {
            this.row = row;
            this.reason = reason;
        }
    }
}
