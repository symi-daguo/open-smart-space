/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.schedule;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo.EduSchedulePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo.EduScheduleSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduAttendanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduClassDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduScheduleDO;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduAttendanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduScheduleMapper;
import cn.iocoder.yudao.module.saas.service.edu.clazz.EduClassService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 教育 - 排课 Service 实现
 *
 * 排课的全部价值就在「不让同一个讲师或同一间教室在同一时段被排两次」。
 * 没有冲突检测的排课表和一张普通表格没有区别，所以这里把校验做在写入口。
 */
@Service
@Validated
public class EduScheduleServiceImpl implements EduScheduleService {

    private static final ErrorCode SCHEDULE_NOT_EXISTS = new ErrorCode(1_003_005_001, "排课记录不存在");
    private static final ErrorCode TIME_RANGE_INVALID = new ErrorCode(1_003_005_002, "结束时间必须晚于开始时间");
    private static final ErrorCode TEACHER_CONFLICT = new ErrorCode(1_003_005_003, "该讲师在此时间段已有其他课程");
    private static final ErrorCode CLASSROOM_CONFLICT = new ErrorCode(1_003_005_004, "该教室在此时间段已被占用");
    private static final ErrorCode SCHEDULE_HAS_ATTENDANCE = new ErrorCode(1_003_005_005, "该课次已有 {} 条考勤记录，请先删除考勤再删课次");

    @Resource
    private EduScheduleMapper scheduleMapper;
    @Resource
    private EduClassService classService;
    @Resource
    private EduAttendanceMapper attendanceMapper;

    @Override
    public Long createSchedule(EduScheduleSaveReqVO reqVO) {
        EduClassDO clazz = classService.getClass(reqVO.getClassId());
        validateTimeRange(reqVO);

        EduScheduleDO schedule = BeanUtils.toBean(reqVO, EduScheduleDO.class);
        schedule.setId(null);
        // 讲师留空时继承班级主讲，保证冲突检测有对象可查
        if (schedule.getTeacherId() == null) {
            schedule.setTeacherId(clazz.getTeacherId());
        }
        validateNoConflict(schedule, null);

        scheduleMapper.insert(schedule);
        return schedule.getId();
    }

    @Override
    public void updateSchedule(EduScheduleSaveReqVO reqVO) {
        validateScheduleExists(reqVO.getId());
        EduClassDO clazz = classService.getClass(reqVO.getClassId());
        validateTimeRange(reqVO);

        EduScheduleDO schedule = BeanUtils.toBean(reqVO, EduScheduleDO.class);
        if (schedule.getTeacherId() == null) {
            schedule.setTeacherId(clazz.getTeacherId());
        }
        validateNoConflict(schedule, reqVO.getId());

        scheduleMapper.updateById(schedule);
    }

    @Override
    public void deleteSchedule(Long id) {
        validateScheduleExists(id);
        /*
         * 有考勤的课次不能直接删，与班级删除同一口径：先数引用再删。
         *
         * 原来只删课次本身，edu_attendance 里那批记录就变成孤儿（schedule_id 指向已删课次）：
         * 考勤页按课次查不到、导出对不上、现场点名的人以为系统坏了。
         * 线上此前已留下 2 条（自动化测试残留），本次一并清理。
         */
        Long attendanceCount = attendanceMapper.selectCount(EduAttendanceDO::getScheduleId, id);
        if (attendanceCount != null && attendanceCount > 0) {
            throw exception(SCHEDULE_HAS_ATTENDANCE, attendanceCount);
        }
        scheduleMapper.deleteById(id);
    }

    @Override
    public EduScheduleDO getSchedule(Long id) {
        return validateScheduleExists(id);
    }

    @Override
    public PageResult<EduScheduleDO> getSchedulePage(EduSchedulePageReqVO reqVO) {
        return scheduleMapper.selectPage(reqVO);
    }

    @Override
    public List<EduScheduleDO> getScheduleListByClass(Long classId) {
        return scheduleMapper.selectListByClass(classId);
    }

    private EduScheduleDO validateScheduleExists(Long id) {
        EduScheduleDO schedule = id == null ? null : scheduleMapper.selectById(id);
        if (schedule == null) {
            throw exception(SCHEDULE_NOT_EXISTS);
        }
        return schedule;
    }

    /** 时间格式已由 VO 的 @Pattern 保证是 HH:mm，这里只比大小 */
    private void validateTimeRange(EduScheduleSaveReqVO reqVO) {
        if (reqVO.getStartTime().compareTo(reqVO.getEndTime()) >= 0) {
            throw exception(TIME_RANGE_INVALID);
        }
    }

    /**
     * 讲师与教室的时段冲突。
     *
     * 区间重叠判据：s1 &lt; e2 且 s2 &lt; e1。HH:mm 是定长零填充格式，
     * 字符串比较与时间比较等价，不需要再解析成时间对象。
     *
     * @param selfId 修改时传自己的 id，把自身从冲突集合里排除
     */
    private void validateNoConflict(EduScheduleDO target, Long selfId) {
        if (target.getTeacherId() != null) {
            for (EduScheduleDO other : scheduleMapper.selectByTeacherAndDate(
                    target.getTeacherId(), target.getLessonDate())) {
                if (other.getId().equals(selfId)) {
                    continue;
                }
                if (overlaps(target, other)) {
                    throw exception(TEACHER_CONFLICT);
                }
            }
        }
        if (StrUtil.isNotBlank(target.getClassroom())) {
            for (EduScheduleDO other : scheduleMapper.selectByClassroomAndDate(
                    target.getClassroom(), target.getLessonDate())) {
                if (other.getId().equals(selfId)) {
                    continue;
                }
                if (overlaps(target, other)) {
                    throw exception(CLASSROOM_CONFLICT);
                }
            }
        }
    }

    private static boolean overlaps(EduScheduleDO a, EduScheduleDO b) {
        return a.getStartTime().compareTo(b.getEndTime()) < 0
                && b.getStartTime().compareTo(a.getEndTime()) < 0;
    }
}
