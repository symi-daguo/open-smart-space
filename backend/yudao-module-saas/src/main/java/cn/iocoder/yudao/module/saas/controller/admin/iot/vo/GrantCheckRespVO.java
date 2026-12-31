/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 当前登录用户对某台实例的权限探测结果
 *
 * 前端用它决定「新增/编辑/删除/同步」这些按钮显不显示。
 * 不要用它做安全校验 —— 校验一律在后端方法上做，
 * 前端隐藏按钮只是省得用户点了才报错，不是权限边界。
 */
@Schema(description = "管理后台 - 实例权限探测 Response VO")
@Data
public class GrantCheckRespVO {

    @Schema(description = "HA 实例编号", example = "1")
    private Long instanceId;

    @Schema(description = "当前用户的授权级别，无权限时为 null；不限权时按 3（管理）返回", example = "1")
    private Integer grantLevel;

    @Schema(description = "能否查看", example = "true")
    private Boolean canView;

    @Schema(description = "能否控制（开关设备、下发场景）", example = "false")
    private Boolean canControl;

    @Schema(description = "能否管理（同步设备、改实例配置、生成 frp）", example = "false")
    private Boolean canManage;

    @Schema(description = "是否不限权（超管，或该租户还没配过任何授权）", example = "false")
    private Boolean unrestricted;

}
