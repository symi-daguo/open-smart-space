/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 客户池统计（客户列表顶部 4 张统计卡）
 *
 * 与列表页前端「本页合计」的区别：这 4 个数字是**全租户**口径，
 * 不是当前页口径 —— 老板关心的是「公海里还剩多少」，翻页不能变。
 */
@Schema(description = "管理后台 - 客户池统计")
@Data
public class CustomerPoolStatVO {

    @Schema(description = "公海客户数", example = "128")
    private Long poolCount;

    @Schema(description = "私海客户数（已分配）", example = "512")
    private Long privateCount;

    @Schema(description = "我的客户数（owner_id = 当前登录人）", example = "37")
    private Long myCount;

    @Schema(description = "今日新增且仍未分配的客户数", example = "6")
    private Long unassignedToday;
}
