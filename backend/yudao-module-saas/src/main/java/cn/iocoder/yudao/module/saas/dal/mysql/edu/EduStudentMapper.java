/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.edu;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.student.vo.EduStudentPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduStudentDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EduStudentMapper extends BaseMapperX<EduStudentDO> {

    default PageResult<EduStudentDO> selectPage(EduStudentPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<EduStudentDO>()
                .likeIfPresent(EduStudentDO::getName, reqVO.getName())
                .likeIfPresent(EduStudentDO::getPhone, reqVO.getPhone())
                .eqIfPresent(EduStudentDO::getSource, reqVO.getSource())
                .eqIfPresent(EduStudentDO::getStatus, reqVO.getStatus())
                .orderByDesc(EduStudentDO::getId));
    }
}
