/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.edu;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.teacher.vo.EduTeacherPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduTeacherDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EduTeacherMapper extends BaseMapperX<EduTeacherDO> {

    default PageResult<EduTeacherDO> selectPage(EduTeacherPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<EduTeacherDO>()
                .likeIfPresent(EduTeacherDO::getName, reqVO.getName())
                .eqIfPresent(EduTeacherDO::getStatus, reqVO.getStatus())
                .orderByAsc(EduTeacherDO::getSort)
                .orderByDesc(EduTeacherDO::getId));
    }
}
