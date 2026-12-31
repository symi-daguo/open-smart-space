/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.student;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo.EduStudentPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo.EduStudentSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduStudentDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduAttendanceDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduEnrollmentDO;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduAttendanceMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduEnrollmentMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduStudentMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 教育 - 学员 Service 实现
 */
@Service
@Validated
public class EduStudentServiceImpl implements EduStudentService {

    private static final ErrorCode STUDENT_NOT_EXISTS = new ErrorCode(1_003_002_001, "学员不存在");
    private static final ErrorCode STUDENT_PHONE_DUPLICATE = new ErrorCode(1_003_002_002, "该手机号已被其他学员使用");
    private static final ErrorCode STUDENT_IN_USE = new ErrorCode(1_003_002_003,
            "该学员还有 {} 条报名、{} 条考勤记录，请先删除它们");

    @Resource
    private EduStudentMapper studentMapper;
    @Resource
    private EduEnrollmentMapper enrollmentMapper;
    @Resource
    private EduAttendanceMapper attendanceMapper;

    @Override
    public Long createStudent(EduStudentSaveReqVO reqVO) {
        validatePhoneUnique(null, reqVO.getPhone());
        EduStudentDO student = BeanUtils.toBean(reqVO, EduStudentDO.class);
        student.setId(null);
        studentMapper.insert(student);
        return student.getId();
    }

    @Override
    public void updateStudent(EduStudentSaveReqVO reqVO) {
        validateStudentExists(reqVO.getId());
        validatePhoneUnique(reqVO.getId(), reqVO.getPhone());
        studentMapper.updateById(BeanUtils.toBean(reqVO, EduStudentDO.class));
    }

    @Override
    public void deleteStudent(Long id) {
        validateStudentExists(id);
        // 与班级删除同一口径：先数引用再删。学员被删后报名/考勤里的 student_id
        // 指向空气，考勤页姓名回填失败会显示成 "#id"。
        Long enrollmentCount = enrollmentMapper.selectCount(EduEnrollmentDO::getStudentId, id);
        Long attendanceCount = attendanceMapper.selectCount(EduAttendanceDO::getStudentId, id);
        if ((enrollmentCount != null && enrollmentCount > 0)
                || (attendanceCount != null && attendanceCount > 0)) {
            throw exception(STUDENT_IN_USE, enrollmentCount, attendanceCount);
        }
        studentMapper.deleteById(id);
    }

    @Override
    public EduStudentDO getStudent(Long id) {
        return validateStudentExists(id);
    }

    @Override
    public PageResult<EduStudentDO> getStudentPage(EduStudentPageReqVO reqVO) {
        return studentMapper.selectPage(reqVO);
    }

    @Override
    public List<EduStudentDO> getStudentList() {
        return studentMapper.selectList(new LambdaQueryWrapperX<EduStudentDO>()
                .orderByDesc(EduStudentDO::getId));
    }

    private EduStudentDO validateStudentExists(Long id) {
        if (id == null) {
            throw exception(STUDENT_NOT_EXISTS);
        }
        EduStudentDO student = studentMapper.selectById(id);
        if (student == null) {
            throw exception(STUDENT_NOT_EXISTS);
        }
        return student;
    }

    private void validatePhoneUnique(Long id, String phone) {
        if (phone == null || phone.isBlank()) {
            return;
        }
        // 同课程：库里若已有同号脏数据，selectOne 查到多行会抛 TooManyResultsException，
        // 表现为「新建学员直接 500」而不是提示手机号重复。统一 selectList + LIMIT 1。
        List<EduStudentDO> existsList = studentMapper.selectList(new LambdaQueryWrapperX<EduStudentDO>()
                .eq(EduStudentDO::getPhone, phone)
                .last("LIMIT 1"));
        EduStudentDO exists = existsList.isEmpty() ? null : existsList.get(0);
        if (exists != null && !exists.getId().equals(id)) {
            throw exception(STUDENT_PHONE_DUPLICATE);
        }
    }
}
