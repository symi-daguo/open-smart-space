/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.student;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo.EduStudentPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo.EduStudentSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduStudentDO;

import java.util.List;

/**
 * 教育 - 学员 Service
 */
public interface EduStudentService {

    Long createStudent(EduStudentSaveReqVO reqVO);

    void updateStudent(EduStudentSaveReqVO reqVO);

    void deleteStudent(Long id);

    EduStudentDO getStudent(Long id);

    PageResult<EduStudentDO> getStudentPage(EduStudentPageReqVO reqVO);

    List<EduStudentDO> getStudentList();
}
