/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.teacher;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo.EduTeacherPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo.EduTeacherSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduTeacherDO;

import java.util.List;

/**
 * 教育 - 讲师 Service
 */
public interface EduTeacherService {

    Long createTeacher(EduTeacherSaveReqVO reqVO);

    void updateTeacher(EduTeacherSaveReqVO reqVO);

    void deleteTeacher(Long id);

    EduTeacherDO getTeacher(Long id);

    PageResult<EduTeacherDO> getTeacherPage(EduTeacherPageReqVO reqVO);

    /** 启用中的讲师（下拉选择用） */
    List<EduTeacherDO> getTeacherList();

    /**
     * 全部讲师（含停用），用于历史数据回填姓名。
     *
     * <p>停用讲师的课次/班级仍然存在，列表回填如果只查启用中的，讲师列会变成 "-"，
     * 看起来像数据丢了。下拉选择仍应使用 {@link #getTeacherList()}。
     */
    List<EduTeacherDO> getTeacherListAll();
}
