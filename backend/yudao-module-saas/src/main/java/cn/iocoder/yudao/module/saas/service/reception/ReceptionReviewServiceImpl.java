/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.reception;

import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.ReceptionReviewSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.review.ReceptionReviewDO;
import cn.iocoder.yudao.module.saas.dal.mysql.reception.ReceptionMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.review.ReceptionReviewMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;

@Service
public class ReceptionReviewServiceImpl implements ReceptionReviewService {

    @Resource private ReceptionReviewMapper reviewMapper;
    @Resource private ReceptionMapper receptionMapper;

    @Override
    public ReceptionReviewDO getByReceptionId(Long receptionId) {
        ReceptionDO reception = receptionMapper.selectById(receptionId);
        if (reception == null) {
            throw exception0(404, "接待记录不存在");
        }
        DeptScopeUtils.assertSameDept(reception.getDeptId());
        return reviewMapper.selectByReceptionId(receptionId);
    }

    @Override
    public Long saveReview(ReceptionReviewSaveReqVO reqVO) {
        ReceptionDO reception = receptionMapper.selectById(reqVO.getReceptionId());
        if (reception == null) {
            throw exception0(404, "接待记录不存在");
        }
        DeptScopeUtils.assertSameDept(reception.getDeptId());
        ReceptionReviewDO existing = reviewMapper.selectByReceptionId(reqVO.getReceptionId());
        ReceptionReviewDO entity = existing == null ? new ReceptionReviewDO() : existing;
        entity.setReceptionId(reqVO.getReceptionId());
        entity.setOutcome(reqVO.getOutcome() == null ? 0 : reqVO.getOutcome());
        entity.setReason(reqVO.getReason());
        entity.setCompetitor(reqVO.getCompetitor());
        entity.setSummary(reqVO.getSummary());
        entity.setImprovement(reqVO.getImprovement());
        entity.setNextTask(reqVO.getNextTask());
        entity.setNextTaskDue(reqVO.getNextTaskDue());
        entity.setOwnerUserId(reqVO.getOwnerUserId());
        entity.setRemark(reqVO.getRemark());
        entity.setDeptId(reception.getDeptId());
        if (existing == null) {
            entity.setTaskStatus(reqVO.getNextTask() != null && !reqVO.getNextTask().isBlank() ? 0 : 1);
            entity.setCompletedTime(entity.getTaskStatus() == 1 ? LocalDateTime.now() : null);
            reviewMapper.insert(entity);
        } else {
            entity.setTaskStatus(reqVO.getNextTask() != null && !reqVO.getNextTask().isBlank() ? 0 : 1);
            if (entity.getTaskStatus() == 0) {
                entity.setCompletedTime(null);
            } else if (entity.getCompletedTime() == null) {
                entity.setCompletedTime(LocalDateTime.now());
            }
            reviewMapper.updateById(entity);
        }
        return entity.getId();
    }

    @Override
    public void completeTask(Long id) {
        ReceptionReviewDO review = reviewMapper.selectById(id);
        if (review == null) {
            throw exception0(404, "复盘记录不存在");
        }
        DeptScopeUtils.assertSameDept(review.getDeptId());
        if (review.getTaskStatus() != null && review.getTaskStatus() == 1) {
            return;
        }
        review.setTaskStatus(1);
        review.setCompletedTime(LocalDateTime.now());
        reviewMapper.updateById(review);
    }

    @Override
    public void deleteByReceptionId(Long receptionId) {
        ReceptionReviewDO review = reviewMapper.selectByReceptionId(receptionId);
        if (review != null) {
            reviewMapper.deleteById(review.getId());
        }
    }
}
