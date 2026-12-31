/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.schedule;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo.EduSchedulePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo.EduScheduleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo.EduScheduleSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduClassDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduScheduleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduTeacherDO;
import cn.iocoder.yudao.module.saas.service.edu.clazz.EduClassService;
import cn.iocoder.yudao.module.saas.service.edu.schedule.EduScheduleService;
import cn.iocoder.yudao.module.saas.service.edu.teacher.EduTeacherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 教育排课
 */
@Tag(name = "管理后台 - 教育排课")
@RestController
@RequestMapping("/saas/edu-schedule")
@Validated
public class EduScheduleController {

    @Resource
    private EduScheduleService scheduleService;
    @Resource
    private EduClassService classService;
    @Resource
    private EduTeacherService teacherService;

    @PostMapping("/create")
    @Operation(summary = "创建排课")
    @PreAuthorize("@ss.hasPermission('saas:edu-schedule:create')")
    public CommonResult<Long> createSchedule(@Valid @RequestBody EduScheduleSaveReqVO createReqVO) {
        return success(scheduleService.createSchedule(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新排课")
    @PreAuthorize("@ss.hasPermission('saas:edu-schedule:update')")
    public CommonResult<Boolean> updateSchedule(@Valid @RequestBody EduScheduleSaveReqVO updateReqVO) {
        scheduleService.updateSchedule(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除排课")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-schedule:delete')")
    public CommonResult<Boolean> deleteSchedule(@RequestParam("id") Long id) {
        scheduleService.deleteSchedule(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得排课")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-schedule:query')")
    public CommonResult<EduScheduleRespVO> getSchedule(@RequestParam("id") Long id) {
        EduScheduleRespVO vo = BeanUtils.toBean(scheduleService.getSchedule(id), EduScheduleRespVO.class);
        fillNames(List.of(vo));
        return success(vo);
    }

    @GetMapping("/page")
    @Operation(summary = "获得排课分页")
    @PreAuthorize("@ss.hasPermission('saas:edu-schedule:query')")
    public CommonResult<PageResult<EduScheduleRespVO>> getSchedulePage(@Valid EduSchedulePageReqVO pageReqVO) {
        PageResult<EduScheduleRespVO> page = BeanUtils.toBean(
                scheduleService.getSchedulePage(pageReqVO), EduScheduleRespVO.class);
        fillNames(page.getList());
        return success(page);
    }

    @GetMapping("/list-by-class")
    @Operation(summary = "获得某班级的排课列表", description = "考勤页按课次登记时用")
    @Parameter(name = "classId", description = "班级编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-schedule:query')")
    public CommonResult<List<EduScheduleRespVO>> getScheduleListByClass(@RequestParam("classId") Long classId) {
        List<EduScheduleRespVO> list = BeanUtils.toBean(
                scheduleService.getScheduleListByClass(classId), EduScheduleRespVO.class);
        fillNames(list);
        return success(list);
    }

    /**
     * 回填班级名与讲师名。
     *
     * 用两次全量 list 建映射，而不是每条记录再查一次 —— 列表 50 条时后者就是 100 次查库。
     * 班级和讲师都是小表（几十到几百行），一次取回更划算。
     */
    private void fillNames(List<EduScheduleRespVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        Map<Long, String> classNames = classService.getClassList().stream()
                .collect(Collectors.toMap(EduClassDO::getId, EduClassDO::getName, (a, b) -> a));
        Map<Long, String> teacherNames = teacherService.getTeacherListAll().stream()
                .collect(Collectors.toMap(EduTeacherDO::getId, EduTeacherDO::getName, (a, b) -> a));
        for (EduScheduleRespVO vo : list) {
            if (vo.getClassId() != null) {
                vo.setClassName(classNames.get(vo.getClassId()));
            }
            if (vo.getTeacherId() != null) {
                vo.setTeacherName(teacherNames.get(vo.getTeacherId()));
            }
        }
    }
}
