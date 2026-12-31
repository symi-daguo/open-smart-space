/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.iocoder.yudao.module.saas.controller.admin.system.vo.EffectivePermissionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.GrantCandidateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.UserOptionRespVO;

import java.util.List;

/**
 * 员工个体授权 Service（读侧：候选树 + 最终生效）
 *
 * 与 {@link UserGrantService} 分开：一个改数据、一个算数据，
 * 算的部分要复用底座的「角色 → 菜单」口径，改的部分要管事务与缓存。
 */
public interface UserGrantQueryService {

    /**
     * 员工下拉列表（授权页左侧栏）
     *
     * 只回 id / 账号 / 姓名 / 手机号，按关键字在内存里过滤（租户内员工数是百级，不是万级）。
     *
     * @param keyword 账号/姓名/手机号关键字，可为空表示不过滤
     * @return 员工列表（最多 100 条，避免一次拉全租户）
     */
    List<UserOptionRespVO> getUserOptions(String keyword);

    /**
     * 可授予的权限树（system_menu 里 type=3 的按钮，按 目录 → 菜单 → 按钮 组织）
     *
     * 节点上会标出「角色已带来」「已配置个体授权」，前端据此置灰，避免重复授予。
     *
     * @param userId 员工编号
     * @return 权限树（可能为空数组：一个按钮权限都没有的新库）
     */
    List<GrantCandidateRespVO> getCandidates(Long userId);

    /**
     * 该员工最终生效的权限串（角色 + 个体授予 - 显式拒绝）
     *
     * 口径必须与后端鉴权一致（{@code PermissionServiceImpl#hasAnyPermissions}），
     * 否则这个页面就成了「看起来对、实际不对」的摆设。
     *
     * @param userId 员工编号
     * @return 合并结果（含明细，便于管理员核对「为什么他没有这个权限」）
     */
    EffectivePermissionRespVO getEffective(Long userId);

}
