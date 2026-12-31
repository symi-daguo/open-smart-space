/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 签约状态同步结果
 *
 * 三个数必须一起回：只回「同步成功 N 个」时，运维不知道到底扫了多少、
 * 剩多少还在签约中，就没法判断这次同步是「本来就是 0」还是「漏了」。
 */
@Schema(description = "管理后台 - 签约状态同步结果")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProjectSignSyncRespVO {

    @Schema(description = "扫描到的签约中项目数", example = "6")
    private Integer scannedCount;

    @Schema(description = "本次确认为已签约的项目数", example = "4")
    private Integer confirmedCount;

    @Schema(description = "仍未签署完成（合同看不到 / 状态不是已签署）", example = "2")
    private Integer pendingCount;

}
