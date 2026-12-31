/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.stats;

import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.MemberWorkloadRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.stats.vo.StatsWorkbenchRowVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 工作台当前项目选取 / 进度取整 / 下一项待办 / 成员工作量排序的纯逻辑单测。
 *
 * 不依赖真实 DB：mapper 侧的 SQL 排序与租户过滤不在此重复验证，这里锁死 Service 层口径。
 */
class WorkbenchWorkloadTest {

    private static StatsWorkbenchRowVO.CurrentProjectRow project(Long id, Long managerId) {
        StatsWorkbenchRowVO.CurrentProjectRow row = new StatsWorkbenchRowVO.CurrentProjectRow();
        row.setId(id);
        row.setManagerId(managerId);
        return row;
    }

    @Test
    @DisplayName("当前项目：本人负责的在建项目优先")
    void mineProjectWins() {
        StatsWorkbenchRowVO.CurrentProjectRow mine = project(10L, 100L);
        StatsWorkbenchRowVO.CurrentProjectRow any = project(20L, 200L);
        assertEquals(10L, WorkbenchServiceImpl.chooseCurrentProject(mine, any).getId());
    }

    @Test
    @DisplayName("当前项目：本人没有负责项目时取数据范围内项目")
    void fallbackToAnyProject() {
        StatsWorkbenchRowVO.CurrentProjectRow any = project(20L, 200L);
        assertEquals(20L, WorkbenchServiceImpl.chooseCurrentProject(null, any).getId());
    }

    @Test
    @DisplayName("当前项目：无在建项目返回 null，不伪造")
    void noProjectIsNull() {
        assertNull(WorkbenchServiceImpl.chooseCurrentProject(null, null));
    }

    @Test
    @DisplayName("进度：已完成 / 总数向下取整")
    void progressFloors() {
        assertEquals(35, WorkbenchServiceImpl.calcProgress(14, 40));
        // 33.33 → 33，不四舍五入
        assertEquals(33, WorkbenchServiceImpl.calcProgress(1, 3));
        assertEquals(82, WorkbenchServiceImpl.calcProgress(33, 40));
        // 无任务返回 0
        assertEquals(0, WorkbenchServiceImpl.calcProgress(0, 0));
        // 完成数大于总数时按总数封顶
        assertEquals(100, WorkbenchServiceImpl.calcProgress(5, 3));
    }

    private static StatsWorkbenchRowVO.NextTaskRow task(Long id, Integer stageSort, Integer actionSort) {
        StatsWorkbenchRowVO.NextTaskRow row = new StatsWorkbenchRowVO.NextTaskRow();
        row.setId(id);
        row.setStageSort(stageSort);
        row.setActionSort(actionSort);
        return row;
    }

    @Test
    @DisplayName("下一项待办：按阶段、操作顺序取第一个")
    void nextTaskPicksFirstInOrder() {
        List<StatsWorkbenchRowVO.NextTaskRow> rows = Arrays.asList(
                task(3L, 3, 2),
                task(1L, 1, 5),
                task(2L, 1, 2),
                task(4L, null, 1));
        StatsWorkbenchRowVO.NextTaskRow picked = WorkbenchServiceImpl.pickNextTask(rows);
        assertEquals(2L, picked.getId());
    }

    @Test
    @DisplayName("下一项待办：无未完成任务返回 null")
    void nextTaskNullWhenEmpty() {
        assertNull(WorkbenchServiceImpl.pickNextTask(new ArrayList<>()));
        assertNull(WorkbenchServiceImpl.pickNextTask(null));
    }

    private static MemberWorkloadRespVO workload(Long userId, long unfinished, long total) {
        MemberWorkloadRespVO vo = new MemberWorkloadRespVO();
        vo.setUserId(userId);
        vo.setUnfinishedTasks(unfinished);
        vo.setTotalTasks(total);
        return vo;
    }

    @Test
    @DisplayName("成员工作量：未完成降序 → 总数降序 → userId 升序")
    void workloadSortOrder() {
        List<MemberWorkloadRespVO> list = new ArrayList<>(Arrays.asList(
                workload(3L, 2, 10),
                workload(1L, 5, 8),
                workload(2L, 5, 12),
                workload(4L, 0, 4)));
        WorkbenchServiceImpl.sortWorkload(list);
        assertEquals(Arrays.asList(2L, 1L, 3L, 4L),
                list.stream().map(MemberWorkloadRespVO::getUserId).toList());
    }

    @Test
    @DisplayName("成员工作量：空列表不报错")
    void workloadEmpty() {
        List<MemberWorkloadRespVO> list = new ArrayList<>();
        WorkbenchServiceImpl.sortWorkload(list);
        assertEquals(0, list.size());
    }
}
