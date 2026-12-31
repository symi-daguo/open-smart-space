/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 部门下的员工（只读列表用，也用于批量取昵称）
 *
 * 只取页面用得到的列：组织架构页面上要显示姓名、账号、手机号、状态，
 * 不需要 system_users 的全部字段（也没有权限在这里返回密码等敏感列）。
 */
@Data
public class DeptUserDTO {

    private Long id;
    private String username;
    private String nickname;
    private String mobile;
    private Long deptId;
    private Integer status;
    private LocalDateTime createTime;
}
