/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.attendance;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo.EduAttendanceMarkReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo.EduAttendancePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduAttendanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduEnrollmentDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduScheduleDO;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduAttendanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduEnrollmentMapper;
import cn.iocoder.yudao.module.saas.service.edu.schedule.EduScheduleService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 教育 - 考勤 Service 实现
 */
@Service
@Validated
public class EduAttendanceServiceImpl implements EduAttendanceService {

    private static final ErrorCode ATTENDANCE_NOT_EXISTS = new ErrorCode(1_003_006_001, "考勤记录不存在");
    /** 报名状态：1 = 审核通过。只有通过的学员才进考勤名单 */
    private static final int ENROLLMENT_APPROVED = 1;
    /** 考勤状态：0 未到 1 到场 2 迟到 3 请假 */
    private static final int STATUS_ABSENT = 0;
    private static final int STATUS_PRESENT = 1;
    private static final int STATUS_LATE = 2;

    @Resource
    private EduAttendanceMapper attendanceMapper;
    @Resource
    private EduEnrollmentMapper enrollmentMapper;
    @Resource
    private EduScheduleService scheduleService;

    /**
     * 按课次生成考勤名单。
     *
     * <p>刻意不加 @Transactional：并发首次生成时两个请求都查不到已有名单、同时 insert，
     * 后到的会撞 uk_edu_attendance 抛 DuplicateKeyException。PG 里语句报错后事务就中止了，
     * 在事务内 catch 再回查只会得到 "current transaction is aborted"，接口仍然 500。
     * 每条 insert 单独兜底、撞了就当「名单已生成」跳过；重复点/并发点都不会插重复行。
     */
    @Override
    public int generateBySchedule(Long scheduleId) {
        EduScheduleDO schedule = scheduleService.getSchedule(scheduleId);

        List<EduEnrollmentDO> approved = enrollmentMapper.selectList(
                new LambdaQueryWrapperX<EduEnrollmentDO>()
                        .eq(EduEnrollmentDO::getClassId, schedule.getClassId())
                        .eq(EduEnrollmentDO::getStatus, ENROLLMENT_APPROVED));
        if (approved.isEmpty()) {
            return 0;
        }

        Set<Long> existing = attendanceMapper.selectExisting(scheduleId).stream()
                .map(EduAttendanceDO::getStudentId)
                .collect(Collectors.toCollection(HashSet::new));

        int added = 0;
        for (EduEnrollmentDO e : approved) {
            if (e.getStudentId() == null || !existing.add(e.getStudentId())) {
                continue;   // 已有考勤记录，跳过（重复点「生成名单」不会插重复行）
            }
            EduAttendanceDO record = new EduAttendanceDO();
            record.setScheduleId(scheduleId);
            record.setStudentId(e.getStudentId());
            record.setStatus(STATUS_ABSENT);
            try {
                attendanceMapper.insert(record);
                added++;
            } catch (DuplicateKeyException ignored) {
                // 并发的另一个请求已经为这个学员生成过名单，按「名单已生成」处理
            }
        }
        return added;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void mark(EduAttendanceMarkReqVO reqVO) {
        List<Long> ids = reqVO.getItems().stream()
                .map(EduAttendanceMarkReqVO.Item::getId)
                .collect(Collectors.toList());
        // 一次取回全部目标记录，既能校验存在性，也避免逐条 selectById
        Set<Long> valid = attendanceMapper.selectByIds(ids).stream()
                .map(EduAttendanceDO::getId)
                .collect(Collectors.toSet());
        for (Long id : ids) {
            if (!valid.contains(id)) {
                throw exception(ATTENDANCE_NOT_EXISTS);
            }
        }

        LocalDateTime now = LocalDateTime.now();
        for (EduAttendanceMarkReqVO.Item item : reqVO.getItems()) {
            // 只有「到场/迟到」才有签到时刻；未到、请假必须是 null
            LocalDateTime checkTime = null;
            if (item.getStatus() == STATUS_PRESENT || item.getStatus() == STATUS_LATE) {
                checkTime = now;
            }
            /*
             * 用显式 set 而不是 updateById：MyBatis-Plus 默认 NOT_NULL 更新策略会跳过值为 null 的字段，
             * 原来 update.setCheckTime(null) 实际不生成 SET check_time = NULL，
             * 导致「把到场改回未到」后仍残留上一次的签到时间（线上实测复现）。
             * 这里用 LambdaUpdateWrapper 强制写 check_time，语义与页面显示才对得上。
             */
            attendanceMapper.update(null, Wrappers.<EduAttendanceDO>lambdaUpdate()
                    .eq(EduAttendanceDO::getId, item.getId())
                    .set(EduAttendanceDO::getStatus, item.getStatus())
                    // 只在调用方真的带了 remark 时才覆盖：该字段是可选的，
                    // 无条件 set 会把原有备注写成 NULL（updateById 的 NOT_NULL 策略原本不会）
                    .set(item.getRemark() != null, EduAttendanceDO::getRemark, item.getRemark())
                    .set(EduAttendanceDO::getCheckTime, checkTime));
        }
    }

    @Override
    public void delete(Long id) {
        if (id == null || attendanceMapper.selectById(id) == null) {
            throw exception(ATTENDANCE_NOT_EXISTS);
        }
        attendanceMapper.deleteById(id);
    }

    @Override
    public PageResult<EduAttendanceDO> getPage(EduAttendancePageReqVO reqVO) {
        return attendanceMapper.selectPage(reqVO);
    }

    @Override
    public List<EduAttendanceDO> getListBySchedule(Long scheduleId) {
        return attendanceMapper.selectByScheduleId(scheduleId);
    }
}
