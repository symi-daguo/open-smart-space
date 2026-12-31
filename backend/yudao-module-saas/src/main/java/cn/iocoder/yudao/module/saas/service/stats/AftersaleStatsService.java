/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsAftersaleReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsAftersaleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCommonVO;

import java.util.List;

/**
 * 售后统计 Service
 *
 * 全部只读。售后工单的状态流转在 AftersaleService 里，这里只做聚合，
 * 一个写操作都没有 —— 统计页一旦能写，就会出现「打开看一眼就把单改了」。
 */
public interface AftersaleStatsService {

    /** KPI 五个数（前四个按区间，超时数按当前时点） */
    StatsAftersaleRespVO.Kpi getKpi(StatsAftersaleReqVO reqVO);

    /** 近 30 天每日新建 / 完工（双线），缺天补 0 */
    StatsAftersaleRespVO.Trend getTrend(StatsAftersaleReqVO reqVO);

    /** 按售后类型分布（环形图数据） */
    List<StatsCommonVO.CodeCount> getTypeDistribution(StatsAftersaleReqVO reqVO);

    /** 按来源分布（柱状图数据） */
    List<StatsCommonVO.CodeCount> getSourceDistribution(StatsAftersaleReqVO reqVO);

    /** 处理工单数 TOP 10，带平均处理时长 */
    List<StatsAftersaleRespVO.Worker> getWorkerRank(StatsAftersaleReqVO reqVO);

    /** 超时未完成清单（不受日期区间限制，按建单时间升序） */
    List<StatsAftersaleRespVO.OverdueTicket> getOverdueList(StatsAftersaleReqVO reqVO);

}
