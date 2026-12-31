/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsCustomerRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsDashboardRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsFinanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsProjectRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsPurchaseRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsQueryReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsStockRespVO;

/**
 * 数据统计 Service
 *
 * 全部只读。没有 create / update / delete —— 统计页一旦有写操作，
 * 就会出现「打开看一眼就把数据改了」这种事。
 */
public interface StatsService {

    /**
     * 工作台 KPI（固定看本月，不受前端传参影响）
     */
    StatsDashboardRespVO getDashboard();

    /**
     * 客户统计
     */
    StatsCustomerRespVO getCustomerStats(StatsQueryReqVO reqVO);

    /**
     * 项目统计
     */
    StatsProjectRespVO getProjectStats(StatsQueryReqVO reqVO);

    /**
     * 采购统计
     */
    StatsPurchaseRespVO getPurchaseStats(StatsQueryReqVO reqVO);

    /**
     * 库存统计
     */
    StatsStockRespVO getStockStats(StatsQueryReqVO reqVO);

    /**
     * 财务统计
     */
    StatsFinanceRespVO getFinanceStats(StatsQueryReqVO reqVO);

}
