/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.schedule;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo.EduSchedulePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.schedule.vo.EduScheduleSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduScheduleDO;

import java.util.List;

/**
 * 教育 - 排课 Service
 */
public interface EduScheduleService {

    Long createSchedule(EduScheduleSaveReqVO reqVO);

    void updateSchedule(EduScheduleSaveReqVO reqVO);

    void deleteSchedule(Long id);

    EduScheduleDO getSchedule(Long id);

    PageResult<EduScheduleDO> getSchedulePage(EduSchedulePageReqVO reqVO);

    List<EduScheduleDO> getScheduleListByClass(Long classId);
}
