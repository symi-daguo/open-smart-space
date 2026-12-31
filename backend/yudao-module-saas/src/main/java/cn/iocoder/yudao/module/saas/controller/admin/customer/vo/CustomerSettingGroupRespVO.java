/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.customer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 客户设置分组 Response VO（一个 dict_key 一组）
 *
 * groups 固定 6 组，空组也会返回：
 *   前端左侧 tab 是固定的 6 个，某一组没有选项时 tab 仍然要在，
 *   否则管理员会以为「房屋类型这一组不存在」，跑去新建一个同义的 key。
 */
@Schema(description = "管理后台 - 客户设置分组 Response VO")
@Data
public class CustomerSettingGroupRespVO {

    @Schema(description = "分组键", example = "house_type")
    private String dictKey;

    @Schema(description = "分组显示名", example = "房屋类型")
    private String dictLabel;

    @Schema(description = "该组下的选项（按 sort 升序，含停用项）")
    private List<CustomerSettingDictRespVO> options;
}
