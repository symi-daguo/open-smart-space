/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.search.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 全局命令面板结果条目
 *
 * <p>统一跨客户 / 项目 / 产品 / 接待 / 施工任务五种实体类型；
 * {@code id} 一律字符串，避免雪花 id 超过 JS 安全整数精度丢失。</p>
 */
@Schema(description = "管理后台 - 全局搜索结果条目")
@Data
public class GlobalSearchItemVO {

    @Schema(description = "结果类型：customer / project / product / reception / task", example = "customer")
    private String type;

    @Schema(description = "实体编号（字符串，防雪花 id 精度丢失）")
    private String id;

    @Schema(description = "主标题")
    private String title;

    @Schema(description = "副标题（编号 / 客户名 / 型号等辅助信息，手机号已脱敏）")
    private String subtitle;

    @Schema(description = "前端可直达路由（含 query）")
    private String route;

    @Schema(description = "图标（ep: 等已有图标名，可空）")
    private String icon;

    public GlobalSearchItemVO() {
    }

    public GlobalSearchItemVO(String type, String id, String title, String subtitle, String route, String icon) {
        this.type = type;
        this.id = id;
        this.title = title;
        this.subtitle = subtitle;
        this.route = route;
        this.icon = icon;
    }
}
