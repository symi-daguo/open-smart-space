/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardOverviewRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardProjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DashboardTrendRespVO;

/**
 * IoT 数据看板 Service
 *
 * 纯读：不写任何业务数据，不调 HA，不触发同步。
 * 打开看板不应该对现场设备产生任何副作用（老板一天开几十次）。
 */
public interface DashboardService {

    /**
     * 全局总览：KPI + 各项目统计 + 设备类型分布 + 实例异常提醒
     */
    DashboardOverviewRespVO getOverview();

    /**
     * 不计实例授权的总览（供免登录大屏使用）
     *
     * 为什么不复用 getOverview：那个方法按当前登录用户过滤实例，
     * 而匿名请求 getLoginUserId() 是 null，getAccessibleInstanceIds(null)
     * 会返回空集（安全设计：没登录 = 什么都看不到），
     * 结果是大屏上一片 0。
     *
     * 这里只给聚合计数，不含任何可按 id 反查的明细，所以放开是安全的。
     */
    DashboardOverviewRespVO getOverviewWithoutGrant();

    /**
     * 单项目看板
     *
     * @param projectId 项目编号，为空时抛 DASHBOARD_PROJECT_REQUIRED；
     *                  项目不存在/不属于当前租户时返回 project 为 null 的空结构（不抛异常）
     */
    DashboardProjectRespVO getProjectDashboard(Long projectId);

    /**
     * 近 N 天设备增长趋势
     *
     * @param days 天数，为空取 7，超出 1~90 会被夹到边界
     */
    DashboardTrendRespVO getTrend(Integer days);

}
