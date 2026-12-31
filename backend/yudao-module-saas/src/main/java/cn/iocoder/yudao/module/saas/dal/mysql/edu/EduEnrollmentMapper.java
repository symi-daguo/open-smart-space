/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.edu;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo.EduEnrollmentPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduEnrollmentDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EduEnrollmentMapper extends BaseMapperX<EduEnrollmentDO> {

    default PageResult<EduEnrollmentDO> selectPage(EduEnrollmentPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<EduEnrollmentDO>()
                .eqIfPresent(EduEnrollmentDO::getStudentId, reqVO.getStudentId())
                .eqIfPresent(EduEnrollmentDO::getClassId, reqVO.getClassId())
                .eqIfPresent(EduEnrollmentDO::getStatus, reqVO.getStatus())
                .eqIfPresent(EduEnrollmentDO::getPayStatus, reqVO.getPayStatus())
                .orderByDesc(EduEnrollmentDO::getId));
    }

    default EduEnrollmentDO selectByStudentAndClass(Long studentId, Long classId) {
        return selectOne(new LambdaQueryWrapperX<EduEnrollmentDO>()
                .eq(EduEnrollmentDO::getStudentId, studentId)
                .eq(EduEnrollmentDO::getClassId, classId));
    }
}
