/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.course;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo.EduCoursePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo.EduCourseSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduCourseDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduClassDO;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduClassMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.edu.EduCourseMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 教育 - 课程 Service 实现
 */
@Service
@Validated
public class EduCourseServiceImpl implements EduCourseService {

    /** 课程不存在；用模块自己的号段，避免和 yudao 原生错误码撞车 */
    private static final ErrorCode COURSE_NOT_EXISTS = new ErrorCode(1_003_001_001, "课程不存在");
    private static final ErrorCode COURSE_NAME_DUPLICATE = new ErrorCode(1_003_001_002, "课程名称已存在");
    private static final ErrorCode COURSE_IN_USE = new ErrorCode(1_003_001_003, "该课程下还有 {} 个班级，请先删除它们");

    @Resource
    private EduCourseMapper courseMapper;
    @Resource
    private EduClassMapper classMapper;

    @Override
    public Long createCourse(EduCourseSaveReqVO reqVO) {
        validateNameUnique(null, reqVO.getName());
        EduCourseDO course = BeanUtils.toBean(reqVO, EduCourseDO.class);
        course.setId(null);
        courseMapper.insert(course);
        return course.getId();
    }

    @Override
    public void updateCourse(EduCourseSaveReqVO reqVO) {
        validateCourseExists(reqVO.getId());
        validateNameUnique(reqVO.getId(), reqVO.getName());
        courseMapper.updateById(BeanUtils.toBean(reqVO, EduCourseDO.class));
    }

    @Override
    public void deleteCourse(Long id) {
        validateCourseExists(id);
        // 与班级删除同一口径：先数引用再删。课程被删后班级的 course_id 指向空气，
        // 班级列表「课程」列会变成空白，判定不了这门课还开不开。
        Long classCount = classMapper.selectCount(EduClassDO::getCourseId, id);
        if (classCount != null && classCount > 0) {
            throw exception(COURSE_IN_USE, classCount);
        }
        courseMapper.deleteById(id);
    }

    @Override
    public EduCourseDO getCourse(Long id) {
        return validateCourseExists(id);
    }

    @Override
    public PageResult<EduCourseDO> getCoursePage(EduCoursePageReqVO reqVO) {
        return courseMapper.selectPage(reqVO);
    }

    @Override
    public List<EduCourseDO> getCourseList() {
        return courseMapper.selectList(new cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX<EduCourseDO>()
                .eq(EduCourseDO::getStatus, 1)
                .orderByAsc(EduCourseDO::getSort));
    }

    @Override
    public List<EduCourseDO> getCourseListByIds(java.util.Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return courseMapper.selectBatchIds(ids);
    }

    private EduCourseDO validateCourseExists(Long id) {
        if (id == null) {
            throw exception(COURSE_NOT_EXISTS);
        }
        EduCourseDO course = courseMapper.selectById(id);
        if (course == null) {
            throw exception(COURSE_NOT_EXISTS);
        }
        return course;
    }

    /** 同名课程不允许重复建，避免列表里出现两条一模一样的 */
    private void validateNameUnique(Long id, String name) {
        if (name == null || name.isBlank()) {
            return;
        }
        // 不用 selectOne：库里若已有同名脏数据，selectOne 查到多行会抛 TooManyResultsException，
        // 表现为「新建同名校课程直接 500」而不是提示重名。与模块内其它查重统一用 selectList + LIMIT 1。
        List<EduCourseDO> existsList = courseMapper.selectList(new LambdaQueryWrapperX<EduCourseDO>()
                .eq(EduCourseDO::getName, name)
                .last("LIMIT 1"));
        EduCourseDO exists = existsList.isEmpty() ? null : existsList.get(0);
        if (exists != null && !exists.getId().equals(id)) {
            throw exception(COURSE_NAME_DUPLICATE);
        }
    }
}
