/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.attendance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo.EduAttendanceMarkReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.attendance.vo.EduAttendancePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduAttendanceDO;

import java.util.List;

/**
 * 教育 - 考勤 Service
 */
public interface EduAttendanceService {

    /**
     * 按课次生成考勤名单：取该班级「报名审核通过」的学员，已存在的跳过。
     *
     * @return 本次新增的条数（0 表示名单已经齐了）
     */
    int generateBySchedule(Long scheduleId);

    /** 批量标记状态；标记为到场/迟到时写入签到时间 */
    void mark(EduAttendanceMarkReqVO reqVO);

    void delete(Long id);

    PageResult<EduAttendanceDO> getPage(EduAttendancePageReqVO reqVO);

    List<EduAttendanceDO> getListBySchedule(Long scheduleId);
}
