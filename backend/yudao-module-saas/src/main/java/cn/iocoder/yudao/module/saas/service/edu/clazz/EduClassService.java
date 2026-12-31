/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.clazz;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo.EduClassPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.clazz.vo.EduClassSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduClassDO;

import java.util.List;

/**
 * 教育 - 班级 Service
 */
public interface EduClassService {

    Long createClass(EduClassSaveReqVO reqVO);

    void updateClass(EduClassSaveReqVO reqVO);

    void deleteClass(Long id);

    EduClassDO getClass(Long id);

    PageResult<EduClassDO> getClassPage(EduClassPageReqVO reqVO);

    List<EduClassDO> getClassList();

    /** 报名审核通过时 +1（原子自增，避免并发丢更新） */
    void increaseEnrolled(Long classId);

    /** 报名取消/驳回时 -1（不低于 0） */
    void decreaseEnrolled(Long classId);
}
