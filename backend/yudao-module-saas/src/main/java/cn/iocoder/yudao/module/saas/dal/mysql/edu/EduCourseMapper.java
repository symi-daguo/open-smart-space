/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.edu;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.course.vo.EduCoursePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduCourseDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 教育 - 课程 Mapper
 */
@Mapper
public interface EduCourseMapper extends BaseMapperX<EduCourseDO> {

    default PageResult<EduCourseDO> selectPage(EduCoursePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<EduCourseDO>()
                .likeIfPresent(EduCourseDO::getName, reqVO.getName())
                .eqIfPresent(EduCourseDO::getCategory, reqVO.getCategory())
                .eqIfPresent(EduCourseDO::getLevel, reqVO.getLevel())
                .eqIfPresent(EduCourseDO::getStatus, reqVO.getStatus())
                .orderByAsc(EduCourseDO::getSort)
                .orderByDesc(EduCourseDO::getId));
    }
}
