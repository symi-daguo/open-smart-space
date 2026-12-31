/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.MemberTaskRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.MemberWorkloadRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchCategoryDetailRespVO;

import java.util.List;

/**
 * 工作台合并视图 Service
 *
 * 单独一个 Service 而不是往 StatsService 里再加一个方法：
 * StatsServiceImpl 已经有 590 行、覆盖五个统计页，再加 200 行工作台逻辑之后
 * 谁都不敢动那个文件。工作台的口径全部集中在 WorkbenchMapper 一处，好核对。
 */
public interface WorkbenchService {

    /**
     * 一屏取完今天的钱和活
     *
     * 一个接口返回今日 / 本月 / 待办 / 趋势 / 品类 / 在建项目 / 告警 七块，
     * 前端不拼 6 个请求：六个请求各自的加载态、错误态、时序，最后会得到
     * 一张「有的块是今天的、有的块是十分钟前的」报表。
     *
     * @return 工作台数据；算不出来的块为 null（前端显示「—」，不显示 0）
     */
    StatsWorkbenchRespVO getWorkbench();

    /**
     * 日历：某个月里「这天有事」的业务事件（项目开工/完工、施工任务、派工、客户预约/待跟进）
     *
     * @param year  年，为空取今年
     * @param month 月 1-12，为空取本月
     */
    cn.iocoder.yudao.module.saas.controller.admin.stats.vo.WorkbenchCalendarRespVO getCalendar(
            Integer year, Integer month);

    /**
     * 首屏当前项目主卡数据；无在建项目时返回 null，不伪造。
     */
    StatsWorkbenchRespVO.CurrentProject getCurrentProject();

    /**
     * 成员工作量：任务（未完成 / 全部）+ 在建管理项目数，按未完成降序、总数降序、userId 升序。
     * 无数据返回空列表。
     */
    List<MemberWorkloadRespVO> getMemberWorkload();

    /**
     * 某成员作为负责人的任务明细；未完成优先，再按项目、阶段、操作顺序。
     * 不在数据范围内的 userId 返回空列表。
     */
    List<MemberTaskRespVO> getMemberTasks(Long userId);

    /**
     * 品类销售明细（下钻）：与工作台品类占比同一口径（近 90 天已签约方案），空名返回空列表。
     */
    List<WorkbenchCategoryDetailRespVO> getCategoryDetail(String name);

}
