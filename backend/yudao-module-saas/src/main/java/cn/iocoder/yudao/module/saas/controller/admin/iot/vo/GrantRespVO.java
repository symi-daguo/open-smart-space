/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.iot.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 实例授权 Response VO
 *
 * 把实例名、项目名、账号名一起带出去：
 * 授权列表页如果只回 id，前端得为每一行再发三次请求（实例 / 项目 / 用户），
 * 一页 10 行就是 30 个请求。列表接口一次批量查完更省事。
 */
@Schema(description = "管理后台 - 实例授权 Response VO")
@Data
public class GrantRespVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "HA 实例编号", example = "1")
    private Long instanceId;

    @Schema(description = "HA 实例名称", example = "总部 HA")
    private String instanceName;

    @Schema(description = "所属项目编号", example = "1")
    private Long projectId;

    @Schema(description = "所属项目名称", example = "大锅小区 3-1801 全屋智能")
    private String projectName;

    @Schema(description = "账号编号", example = "2")
    private Long userId;

    @Schema(description = "登录账号", example = "zhangsan")
    private String userName;

    @Schema(description = "账号昵称", example = "张师傅")
    private String userNickname;

    @Schema(description = "授权级别：1 查看 2 控制 3 管理", example = "1")
    private Integer grantLevel;

    @Schema(description = "授权级别名称", example = "查看")
    private String grantLevelName;

    @Schema(description = "到期时间，为空表示长期有效")
    private LocalDateTime expireTime;

    @Schema(description = "是否已过期", example = "false")
    private Boolean expired;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

}
