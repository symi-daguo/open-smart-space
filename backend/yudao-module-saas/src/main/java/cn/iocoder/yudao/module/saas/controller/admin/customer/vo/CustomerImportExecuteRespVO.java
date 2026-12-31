/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 客户导入执行 Response VO")
@Data
public class CustomerImportExecuteRespVO {

    /** 失败明细上限：8000 行全失败时不能把 8000 条塞进响应 */
    private static final int MAX_FAILED_DETAILS = 100;

    @Schema(description = "成功新增的客户数", example = "802")
    private Integer inserted = 0;

    @Schema(description = "失败行数（含校验不过、手机号重复、落库异常）", example = "58")
    private Integer failed = 0;

    @Schema(description = "失败明细，最多前 100 条")
    private List<FailedRow> failedDetails = new ArrayList<>();

    @Schema(description = "批次总数（每批 500 行，每批独立事务）", example = "2")
    private Integer batchCount = 0;

    @Schema(description = "失败的批次下标（从 1 开始）；空表示全部成功", example = "[]")
    private List<Integer> failedBatches = new ArrayList<>();

    @Schema(description = "耗时（毫秒）", example = "1200")
    private Long costMs;

    @Schema(description = "提示：例如今天共导入了多少个客户、编号从哪个号开始")
    private List<String> tips = new ArrayList<>();

    /** 记一条失败；超过 100 条只累加计数，不再收明细 */
    public void addFailure(int rowNo, String reason) {
        failed++;
        if (failedDetails.size() < MAX_FAILED_DETAILS) {
            failedDetails.add(new FailedRow(rowNo, reason));
        }
    }

    @Data
    public static class FailedRow {
        @Schema(description = "文件行号", example = "15")
        private Integer row;
        @Schema(description = "原因", example = "手机号已被其他客户占用")
        private String reason;

        public FailedRow() {
        }

        public FailedRow(Integer row, String reason) {
            this.row = row;
            this.reason = reason;
        }
    }
}
