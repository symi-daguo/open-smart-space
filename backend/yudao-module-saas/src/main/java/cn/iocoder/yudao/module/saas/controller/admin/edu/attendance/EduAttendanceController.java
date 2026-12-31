/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.edu.attendance;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo.EduAttendanceMarkReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo.EduAttendancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo.EduAttendanceRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduAttendanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduScheduleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduStudentDO;
import cn.iocoder.yudao.module.saas.service.edu.attendance.EduAttendanceService;
import cn.iocoder.yudao.module.saas.service.edu.schedule.EduScheduleService;
import cn.iocoder.yudao.module.saas.service.edu.student.EduStudentService;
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
 * 管理后台 - 教育考勤
 */
@Tag(name = "管理后台 - 教育考勤")
@RestController
@RequestMapping("/saas/edu-attendance")
@Validated
public class EduAttendanceController {

    @Resource
    private EduAttendanceService attendanceService;
    @Resource
    private EduStudentService studentService;
    @Resource
    private EduScheduleService scheduleService;

    @PostMapping("/generate")
    @Operation(summary = "按课次生成考勤名单", description = "取该班级报名审核通过的学员；已存在的跳过，可重复调用")
    @Parameter(name = "scheduleId", description = "课次编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-attendance:create')")
    public CommonResult<Integer> generate(@RequestParam("scheduleId") Long scheduleId) {
        return success(attendanceService.generateBySchedule(scheduleId));
    }

    @PutMapping("/mark")
    @Operation(summary = "批量标记考勤", description = "一个接口覆盖单条修改与一键全部到场")
    @PreAuthorize("@ss.hasPermission('saas:edu-attendance:update')")
    public CommonResult<Boolean> mark(@Valid @RequestBody EduAttendanceMarkReqVO reqVO) {
        attendanceService.mark(reqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除考勤记录")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-attendance:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        attendanceService.delete(id);
        return success(true);
    }

    @GetMapping("/page")
    @Operation(summary = "获得考勤分页")
    @PreAuthorize("@ss.hasPermission('saas:edu-attendance:query')")
    public CommonResult<PageResult<EduAttendanceRespVO>> getPage(@Valid EduAttendancePageReqVO pageReqVO) {
        PageResult<EduAttendanceRespVO> page = BeanUtils.toBean(
                attendanceService.getPage(pageReqVO), EduAttendanceRespVO.class);
        fillStudent(page.getList());
        return success(page);
    }

    @GetMapping("/list-by-schedule")
    @Operation(summary = "获得某课次的考勤名单", description = "考勤登记页用，附带学员姓名与课次描述")
    @Parameter(name = "scheduleId", description = "课次编号", required = true)
    @PreAuthorize("@ss.hasPermission('saas:edu-attendance:query')")
    public CommonResult<List<EduAttendanceRespVO>> getListBySchedule(@RequestParam("scheduleId") Long scheduleId) {
        List<EduAttendanceRespVO> list = BeanUtils.toBean(
                attendanceService.getListBySchedule(scheduleId), EduAttendanceRespVO.class);
        fillStudent(list);
        EduScheduleDO schedule = scheduleService.getSchedule(scheduleId);
        String text = schedule.getLessonDate() + " " + schedule.getStartTime() + "-" + schedule.getEndTime()
                + (schedule.getTopic() == null ? "" : " " + schedule.getTopic());
        list.forEach(vo -> vo.setScheduleText(text));
        return success(list);
    }

    /** 回填学员姓名/手机号：一次取全表建映射，不按行查库 */
    private void fillStudent(List<EduAttendanceRespVO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        Map<Long, EduStudentDO> students = studentService.getStudentList().stream()
                .collect(Collectors.toMap(EduStudentDO::getId, s -> s, (a, b) -> a));
        for (EduAttendanceRespVO vo : list) {
            EduStudentDO s = students.get(vo.getStudentId());
            if (s != null) {
                vo.setStudentName(s.getName());
                vo.setStudentPhone(s.getPhone());
            }
        }
    }
}
