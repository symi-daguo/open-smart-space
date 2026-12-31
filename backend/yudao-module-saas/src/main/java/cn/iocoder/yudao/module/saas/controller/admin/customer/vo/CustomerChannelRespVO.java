/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 渠道 Response VO（下拉 / 管理列表用，不含统计）
 *
 * 统计口径单独走 {@link CustomerChannelStatRespVO}：
 * 下拉只需要 name，统计要跑聚合 SQL，混在一个接口里会让「打开表单」也打一次全表聚合。
 */
@Schema(description = "管理后台 - 获客渠道 Response VO")
@Data
public class CustomerChannelRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "渠道名称", example = "小区地推")
    private String name;

    @Schema(description = "渠道编码")
    private String code;

    @Schema(description = "排序值")
    private Integer sort;

    @Schema(description = "是否启用：1 启用 0 停用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
