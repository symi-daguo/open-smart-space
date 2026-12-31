/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.edu.enrollment;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo.EduEnrollmentPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.edu.enrollment.vo.EduEnrollmentSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.edu.EduEnrollmentDO;

/**
 * 教育 - 报名 Service
 *
 * 状态机：0 待审 →(approve) 1 通过 / →(reject) 2 驳回；任何状态可 →(cancel) 3 取消。
 * 只有「通过」才占用名额；取消已通过的报名会把名额还回去。
 */
public interface EduEnrollmentService {

    Long createEnrollment(EduEnrollmentSaveReqVO reqVO);

    void updateEnrollment(EduEnrollmentSaveReqVO reqVO);

    void deleteEnrollment(Long id);

    EduEnrollmentDO getEnrollment(Long id);

    PageResult<EduEnrollmentDO> getEnrollmentPage(EduEnrollmentPageReqVO reqVO);

    void approve(Long id);

    void reject(Long id);

    void cancel(Long id);
}
