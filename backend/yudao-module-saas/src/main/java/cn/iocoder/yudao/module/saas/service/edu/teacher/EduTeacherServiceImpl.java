/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.teacher;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo.EduTeacherPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo.EduTeacherSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduTeacherDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduClassDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduScheduleDO;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduClassMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduScheduleMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduTeacherMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 教育 - 讲师 Service 实现
 */
@Service
@Validated
public class EduTeacherServiceImpl implements EduTeacherService {

    private static final ErrorCode TEACHER_NOT_EXISTS = new ErrorCode(1_003_005_001, "讲师不存在");
    private static final ErrorCode TEACHER_IN_USE = new ErrorCode(1_003_005_006,
            "该讲师还有 {} 个班级、{} 个课次，请先删除它们");

    @Resource
    private EduTeacherMapper teacherMapper;
    @Resource
    private EduClassMapper classMapper;
    @Resource
    private EduScheduleMapper scheduleMapper;

    @Override
    public Long createTeacher(EduTeacherSaveReqVO reqVO) {
        EduTeacherDO teacher = BeanUtils.toBean(reqVO, EduTeacherDO.class);
        teacher.setId(null);
        teacherMapper.insert(teacher);
        return teacher.getId();
    }

    @Override
    public void updateTeacher(EduTeacherSaveReqVO reqVO) {
        validateTeacherExists(reqVO.getId());
        teacherMapper.updateById(BeanUtils.toBean(reqVO, EduTeacherDO.class));
    }

    @Override
    public void deleteTeacher(Long id) {
        validateTeacherExists(id);
        // 与班级删除同一口径：先数引用再删。讲师被删后班级/课次的 teacher_id
        // 指向空气，排课列表「讲师」列会变成 "-"。
        Long classCount = classMapper.selectCount(EduClassDO::getTeacherId, id);
        Long scheduleCount = scheduleMapper.selectCount(EduScheduleDO::getTeacherId, id);
        if ((classCount != null && classCount > 0) || (scheduleCount != null && scheduleCount > 0)) {
            throw exception(TEACHER_IN_USE, classCount, scheduleCount);
        }
        teacherMapper.deleteById(id);
    }

    @Override
    public EduTeacherDO getTeacher(Long id) {
        return validateTeacherExists(id);
    }

    @Override
    public PageResult<EduTeacherDO> getTeacherPage(EduTeacherPageReqVO reqVO) {
        return teacherMapper.selectPage(reqVO);
    }

    @Override
    public List<EduTeacherDO> getTeacherList() {
        return teacherMapper.selectList(new LambdaQueryWrapperX<EduTeacherDO>()
                .eq(EduTeacherDO::getStatus, 1)
                .orderByAsc(EduTeacherDO::getSort));
    }

    @Override
    public List<EduTeacherDO> getTeacherListAll() {
        return teacherMapper.selectList(new LambdaQueryWrapperX<EduTeacherDO>()
                .orderByAsc(EduTeacherDO::getSort));
    }

    private EduTeacherDO validateTeacherExists(Long id) {
        if (id == null) {
            throw exception(TEACHER_NOT_EXISTS);
        }
        EduTeacherDO teacher = teacherMapper.selectById(id);
        if (teacher == null) {
            throw exception(TEACHER_NOT_EXISTS);
        }
        return teacher;
    }
}
