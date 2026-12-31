/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 客户导入预检 Response VO")
@Data
public class CustomerImportPrecheckRespVO {

    /** 错误明细上限：8000 行全错时不能把 8000 条塞进响应 */
    private static final int MAX_ERRORS = 100;
    private static final int SAMPLE_SIZE = 3;

    @Schema(description = "文件里的数据行数（不含表头、不含空行）", example = "860")
    private Integer totalRows = 0;

    @Schema(description = "可以导入的行数", example = "802")
    private Integer validRows = 0;

    @Schema(description = "有问题不能导入的行数（含重复行）", example = "58")
    private Integer invalidRows = 0;

    /**
     * 其中「手机号重复」的行数
     *
     * 单独给一个数：客户批量导入最常见的失败就是「这个人已经录过了」，
     * 混在 58 条错误里用户看不出问题集中在哪，会以为是自己表头写错了。
     */
    @Schema(description = "手机号重复的行数（文件内重复 + 库里已存在）", example = "12")
    private Integer duplicateRows = 0;

    @Schema(description = "错误条数总数（一行可能有多条错误；errors 只返回前 100 条）", example = "63")
    private Integer errorCount = 0;

    @Schema(description = "已识别的列，格式「表格里的列名: 系统字段」", example = "[\"姓名: name\", \"手机号: phone\"]")
    private List<String> recognizedColumns = new ArrayList<>();

    @Schema(description = "未识别的列（会被忽略，请人工确认是否需要）", example = "[\"来源渠道\", \"微信\"]")
    private List<String> unrecognizedColumns = new ArrayList<>();

    @Schema(description = "错误明细，最多前 100 条")
    private List<RowError> errors = new ArrayList<>();

    @Schema(description = "前 3 行合法数据的解析结果，让用户确认列映射对不对")
    private List<Map<String, Object>> sampleRows = new ArrayList<>();

    @Schema(description = "解析提示：例如列被忽略、行数接近上限")
    private List<String> tips = new ArrayList<>();

    /**
     * 加一条错误
     *
     * 统计口径统一在这里：invalidRows / errorCount 由调用方按「行」和「错误条」分别累加，
     * 这里只负责「最多收 100 条」。
     */
    public void addError(int rowNo, String field, String value, String reason) {
        if (errors.size() < MAX_ERRORS) {
            errors.add(new RowError(rowNo, field, value, reason));
        }
    }

    public boolean canSample() {
        return sampleRows.size() < SAMPLE_SIZE;
    }

    @Data
    public static class RowError {
        @Schema(description = "文件行号（含表头，与用户在 Excel 里看到的一致）", example = "15")
        private Integer row;
        @Schema(description = "出错字段", example = "phone")
        private String field;
        @Schema(description = "原始值", example = "1380013800")
        private String value;
        @Schema(description = "原因", example = "联系电话必须是 11 位手机号（1 开头），座机请填到「备注」")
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
