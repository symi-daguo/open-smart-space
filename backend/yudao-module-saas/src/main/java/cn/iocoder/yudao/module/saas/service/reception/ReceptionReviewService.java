/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.reception;

import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.ReceptionReviewSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.review.ReceptionReviewDO;

public interface ReceptionReviewService {
    ReceptionReviewDO getByReceptionId(Long receptionId);
    Long saveReview(ReceptionReviewSaveReqVO reqVO);
    void completeTask(Long id);
    void deleteByReceptionId(Long receptionId);
}
