/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.iocoder.yudao.module.saas.controller.admin.system.vo.UserGrantRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.UserGrantSaveReqVO;

import java.util.List;

/**
 * 员工个体授权 Service（写侧 + 列表）
 *
 * 读侧（权限候选树、最终生效权限）在 {@link UserGrantQueryService}，
 * 拆开是为了单文件不超过项目约定的 400 行，也让「改权限」和「算权限」互不干扰。
 */
public interface UserGrantService {

    /**
     * 某员工的个体授权列表（含已过期，过期项在 VO 上标 expired=true）
     *
     * @param userId 员工编号
     * @return 授权列表
     */
    List<UserGrantRespVO> getGrantList(Long userId);

    /**
     * 批量授予 / 拒绝
     *
     * 同一个权限点重复提交时是**改这一条**（改类型 / 改到期 / 改原因），不是插新行：
     * 唯一索引 (tenant_id, user_id, menu_id) 决定了同一权限对同一人只有一条有效记录。
     *
     * @param reqVO 授权请求
     */
    void grant(UserGrantSaveReqVO reqVO);

    /**
     * 撤销一条个体授权（逻辑删除，保留行以便追溯）
     *
     * @param userId 员工编号
     * @param menuId 权限点编号
     */
    void revoke(Long userId, Long menuId);

}
