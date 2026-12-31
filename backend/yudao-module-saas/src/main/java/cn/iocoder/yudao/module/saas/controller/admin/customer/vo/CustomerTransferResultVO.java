/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 离职转移结果 / 预览
 *
 * 同一个对象既做「确认前的预览」也做「执行后的回执」：
 * 预览只读不写，字段含义完全一致，前端可以复用同一套展示。
 */
@Schema(description = "管理后台 - 离职转移结果")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerTransferResultVO {

    @Schema(description = "涉及客户数", example = "23")
    private Long customerCount;

    @Schema(description = "涉及项目数", example = "5")
    private Long projectCount;

    /**
     * 涉及的施工任务数
     *
     * 单独一个数是因为它和项目数不是同一个量级：一个项目默认带 40 条任务，
     * 只显示「5 个项目」的话，接手人根本不知道自己接下来要背 200 条活。
     */
    @Schema(description = "涉及施工任务数", example = "200")
    private Long taskCount;
}
