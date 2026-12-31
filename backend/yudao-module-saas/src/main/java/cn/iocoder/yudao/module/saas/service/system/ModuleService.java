/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.system;

import cn.iocoder.yudao.module.saas.controller.admin.system.vo.ModuleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.system.vo.ModuleUpdateReqVO;

import java.util.List;
import java.util.Set;

/**
 * 板块开关服务。
 *
 * <p>三层共用同一份状态：左侧菜单（前端过滤）、接口门禁（{@code ModuleSwitchFilter}）、
 * Agent 工具（按前缀下架）。状态按租户隔离，缓存 30 秒，修改后立即失效。
 */
public interface ModuleService {

    /** 当前租户的板块清单（含默认值与覆盖值） */
    List<ModuleRespVO> getModuleList();

    /** 修改板块开关 / 排序 */
    void updateModule(ModuleUpdateReqVO reqVO);

    /** 恢复当前租户的默认开关 */
    void resetModules();

    /** 某板块在当前租户下是否启用 */
    boolean isEnabled(String code);

    /** 接口路径是否放行（path 已去掉 /admin-api 前缀） */
    boolean isApiEnabled(String path);

    /** 当前租户已关闭的板块编码 */
    Set<String> getDisabledCodes();

    /** 当前租户已启用板块对应的 Agent 工具前缀（模块关闭时其工具不再暴露） */
    Set<String> getEnabledAgentToolPrefixes();
}