/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.course;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo.EduCoursePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo.EduCourseSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduCourseDO;

import java.util.List;

/**
 * 教育 - 课程 Service
 */
public interface EduCourseService {

    Long createCourse(EduCourseSaveReqVO reqVO);

    void updateCourse(EduCourseSaveReqVO reqVO);

    void deleteCourse(Long id);

    EduCourseDO getCourse(Long id);

    PageResult<EduCourseDO> getCoursePage(EduCoursePageReqVO reqVO);

    /** 下拉用：只取上架课程 */
    List<EduCourseDO> getCourseList();

    /** 按 id 批量查（含已下架），列表回填课程名用，避免逐条查 */
    List<EduCourseDO> getCourseListByIds(java.util.Collection<Long> ids);
}
