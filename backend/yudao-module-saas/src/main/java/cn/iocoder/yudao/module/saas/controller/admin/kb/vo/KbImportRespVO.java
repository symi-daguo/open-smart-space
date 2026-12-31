/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.kb.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 知识库导入结果 Response VO")
@Data
public class KbImportRespVO {

    @Schema(description = "文件里读到的文档条数", example = "12")
    private Integer total;

    @Schema(description = "实际导入的文档数", example = "10")
    private Integer imported;

    @Schema(description = "因同名已存在而跳过的文档数", example = "2")
    private Integer skipped;

    @Schema(description = "导入失败的文档数", example = "0")
    private Integer failed;

    /**
     * 逐条说明（跳过/失败的原因）。
     *
     * 为什么不做成「只给错误」：导入是批量操作，用户最想知道的是
     * 「我导了 12 个，成了 10 个，另外 2 个为什么没进来」。只返数字等于让人去猜。
     * 这里按「文档名：原因」一行一条，前端直接平铺成一个可复制的列表。
     */
    @Schema(description = "逐条说明，形如「产品手册.pdf：同名文档已存在，已跳过」")
    private List<String> messages = new ArrayList<>();
}
