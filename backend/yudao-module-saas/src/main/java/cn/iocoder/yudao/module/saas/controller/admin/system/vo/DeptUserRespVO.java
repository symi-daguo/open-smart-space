/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 部门员工 Response VO（只读）")
@Data
public class DeptUserRespVO {

    @Schema(description = "用户编号", example = "1")
    private Long id;

    @Schema(description = "登录账号", example = "zhangsan")
    private String username;

    @Schema(description = "姓名", example = "张三")
    private String nickname;

    @Schema(description = "手机号", example = "13800138000")
    private String mobile;

    @Schema(description = "状态：0 启用 1 停用")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
