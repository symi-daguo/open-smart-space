package cn.iocoder.yudao.module.saas.service.reception;

import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.ReceptionReviewSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.review.ReceptionReviewDO;

public interface ReceptionReviewService {
    ReceptionReviewDO getByReceptionId(Long receptionId);
    Long saveReview(ReceptionReviewSaveReqVO reqVO);
    void completeTask(Long id);
    void deleteByReceptionId(Long receptionId);
}
