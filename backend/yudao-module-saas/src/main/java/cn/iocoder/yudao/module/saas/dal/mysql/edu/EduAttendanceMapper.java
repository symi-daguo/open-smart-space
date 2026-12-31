/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.edu;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo.EduAttendancePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduAttendanceDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface EduAttendanceMapper extends BaseMapperX<EduAttendanceDO> {

    default PageResult<EduAttendanceDO> selectPage(EduAttendancePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<EduAttendanceDO>()
                .eqIfPresent(EduAttendanceDO::getScheduleId, reqVO.getScheduleId())
                .eqIfPresent(EduAttendanceDO::getStudentId, reqVO.getStudentId())
                .eqIfPresent(EduAttendanceDO::getStatus, reqVO.getStatus())
                .orderByDesc(EduAttendanceDO::getId));
    }

    default List<EduAttendanceDO> selectByScheduleId(Long scheduleId) {
        return selectList(new LambdaQueryWrapperX<EduAttendanceDO>()
                .eq(EduAttendanceDO::getScheduleId, scheduleId)
                .orderByAsc(EduAttendanceDO::getId));
    }

    /** 该课次已有哪些学员的考勤记录 —— 生成名单时用来跳过已存在的 */
    default List<EduAttendanceDO> selectExisting(Long scheduleId) {
        return selectList(new LambdaQueryWrapperX<EduAttendanceDO>()
                .eq(EduAttendanceDO::getScheduleId, scheduleId));
    }
}
