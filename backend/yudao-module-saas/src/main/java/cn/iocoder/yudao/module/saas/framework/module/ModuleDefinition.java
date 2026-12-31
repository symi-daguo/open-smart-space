/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.framework.module;

import java.util.List;

/**
 * 一个业务板块的静态定义。
 *
 * <p>「板块」= 左侧菜单的一个根节点 + 它下面的一组接口 + 它对应的 Agent 工具。
 * 三者必须绑在一起定义，否则很容易出现「菜单隐藏了但接口还能调」「接口关了但 Agent 还在用」
 * 这类只在演示时正常、上线后出问题的状态。
 *
 * @param code               板块编码，落库与前后端交互都用它，发布后不要改
 * @param name               显示名
 * @param path               前端根路由，如 /plan；没有独立菜单的板块可为空
 * @param apiPrefixes        该板块的接口前缀（去掉 /admin-api 后的业务路径），命中即受开关控制
 * @param agentToolPrefixes  Agent 工具名前缀，模块关闭时这些工具一并下架
 * @param core               核心板块：不允许关闭（系统管理/基础设施）
 * @param defaultEnabled     未配置时的默认状态
 * @param defaultSort        未配置时的默认排序
 * @param description        一句话说明，展示在板块管理页
 * @param dependsOn          依赖的板块编码：被依赖方关闭时，本板块的部分关联数据会不可用
 */
public record ModuleDefinition(
        String code,
        String name,
        String path,
        List<String> apiPrefixes,
        List<String> agentToolPrefixes,
        boolean core,
        boolean defaultEnabled,
        int defaultSort,
        String description,
        List<String> dependsOn) {
}