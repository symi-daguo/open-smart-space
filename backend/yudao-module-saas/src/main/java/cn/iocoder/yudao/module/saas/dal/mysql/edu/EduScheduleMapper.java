/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.edu;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo.EduSchedulePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduScheduleDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface EduScheduleMapper extends BaseMapperX<EduScheduleDO> {

    default PageResult<EduScheduleDO> selectPage(EduSchedulePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<EduScheduleDO>()
                .eqIfPresent(EduScheduleDO::getClassId, reqVO.getClassId())
                .eqIfPresent(EduScheduleDO::getTeacherId, reqVO.getTeacherId())
                .eqIfPresent(EduScheduleDO::getStatus, reqVO.getStatus())
                .geIfPresent(EduScheduleDO::getLessonDate, reqVO.getDateFrom())
                .leIfPresent(EduScheduleDO::getLessonDate, reqVO.getDateTo())
                .orderByDesc(EduScheduleDO::getLessonDate)
                .orderByAsc(EduScheduleDO::getStartTime));
    }

    default List<EduScheduleDO> selectListByClass(Long classId) {
        return selectList(new LambdaQueryWrapperX<EduScheduleDO>()
                .eq(EduScheduleDO::getClassId, classId)
                .orderByAsc(EduScheduleDO::getLessonDate)
                .orderByAsc(EduScheduleDO::getStartTime));
    }

    /**
     * 查某讲师某天的全部课次，用于时段冲突检测。
     *
     * 只取同一天的，冲突判断在 Service 里按 "HH:mm" 字符串比较 —— 定长格式下字符串比较
     * 与时间比较等价，不用把两列都转成 time 再算区间。
     */
    default List<EduScheduleDO> selectByTeacherAndDate(Long teacherId, LocalDate lessonDate) {
        return selectList(new LambdaQueryWrapperX<EduScheduleDO>()
                .eq(EduScheduleDO::getTeacherId, teacherId)
                .eq(EduScheduleDO::getLessonDate, lessonDate)
                .ne(EduScheduleDO::getStatus, 2)   // 已取消的不占时段
                .orderByAsc(EduScheduleDO::getStartTime));
    }

    /** 查某教室某天的全部课次，用于教室占用冲突检测 */
    default List<EduScheduleDO> selectByClassroomAndDate(String classroom, LocalDate lessonDate) {
        return selectList(new LambdaQueryWrapperX<EduScheduleDO>()
                .eq(EduScheduleDO::getClassroom, classroom)
                .eq(EduScheduleDO::getLessonDate, lessonDate)
                .ne(EduScheduleDO::getStatus, 2)
                .orderByAsc(EduScheduleDO::getStartTime));
    }

}
