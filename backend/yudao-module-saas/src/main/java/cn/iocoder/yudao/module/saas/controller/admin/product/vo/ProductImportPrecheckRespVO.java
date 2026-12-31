/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.product.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 产品导入预检 Response VO")
@Data
public class ProductImportPrecheckRespVO {

    @Schema(description = "表格里的数据行数（不含表头、不含空行）", example = "12102")
    private Integer totalRows;

    @Schema(description = "可以导入的行数", example = "12080")
    private Integer validRows;

    @Schema(description = "有错误的行数", example = "22")
    private Integer invalidRows;

    @Schema(description = "错误条数总数（一行可能有多条错误；errors 只返回前 100 条）", example = "26")
    private Integer errorCount;

    /**
     * 「合并重复行」减少的行数（勾了开关才有值，否则恒为 0）
     *
     * 前端拿它和 totalRows 一起显示「132 行 → 41 条产品」，
     * 勾错了（比如这份文件本来就是一个产品一行）能立刻看出来。
     */
    @Schema(description = "合并重复行时减少的行数；未勾选合并时恒为 0", example = "91")
    private Integer mergedRows = 0;

    @Schema(description = "已识别的列，格式「表格里的列名: 系统字段」", example = "[\"品名: name\", \"市场价: marketPrice\"]")
    private List<String> recognizedColumns = new ArrayList<>();

    @Schema(description = "未识别的列（会被忽略，请人工确认是否需要）", example = "[\"供应商\", \"重量\"]")
    private List<String> unrecognizedColumns = new ArrayList<>();

    @Schema(description = "错误明细，最多前 100 条")
    private List<RowError> errors = new ArrayList<>();

    @Schema(description = "前 3 行的解析结果，让用户确认列映射对不对")
    private List<Map<String, Object>> sampleRows = new ArrayList<>();

    @Schema(description = "解析提示：例如表格里没有表头、某列为空时的提醒")
    private List<String> tips = new ArrayList<>();

    @Data
    public static class RowError {
        @Schema(description = "Excel 行号（含表头，与用户在 Excel 里看到的一致）", example = "15")
        private Integer row;
        @Schema(description = "出错字段", example = "marketPrice")
        private String field;
        @Schema(description = "原始值", example = "面议")
        private String value;
        @Schema(description = "原因", example = "市场价必须是数字")
        private String reason;

        public RowError() {
        }

        public RowError(Integer row, String field, String value, String reason) {
            this.row = row;
            this.field = field;
            this.value = value;
            this.reason = reason;
        }
    }
}
