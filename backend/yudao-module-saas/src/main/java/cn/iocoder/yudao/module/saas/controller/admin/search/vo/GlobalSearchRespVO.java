/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.search.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 全局搜索响应
 *
 * <p>{@code truncated} 表示某一类结果触达单类上限，前端可提示「结果较多，请缩小关键词」。</p>
 */
@Schema(description = "管理后台 - 全局搜索响应")
@Data
public class GlobalSearchRespVO {

    @Schema(description = "回显关键词")
    private String keyword;

    @Schema(description = "是否有结果被截断")
    private Boolean truncated;

    @Schema(description = "结果条目")
    private List<GlobalSearchItemVO> items = new ArrayList<>();

    public GlobalSearchRespVO() {
    }

    public GlobalSearchRespVO(String keyword, Boolean truncated, List<GlobalSearchItemVO> items) {
        this.keyword = keyword;
        this.truncated = truncated;
        this.items = items;
    }
}
