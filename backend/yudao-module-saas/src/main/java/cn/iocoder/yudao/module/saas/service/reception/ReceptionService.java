/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.reception;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.*;

import java.util.List;

public interface ReceptionService {
    Long createReception(ReceptionSaveReqVO reqVO);
    void updateReception(ReceptionSaveReqVO reqVO);
    void deleteReception(Long id);
    ReceptionRespVO getReception(Long id);
    PageResult<ReceptionRespVO> getReceptionPage(ReceptionPageReqVO reqVO);
    ReceptionStatsRespVO getStats(Long deptId);
    RequirementRespVO getRequirement(Long receptionId);
    RequirementRespVO saveRequirement(RequirementSaveReqVO reqVO);
    /** 由已确认的需求确认单幂等生成/复用方案草稿，推进接待为已转方案；草稿被删除后需 force=true 才重建 */
    RequirementPlanDraftRespVO generatePlanDraft(Long requirementId, boolean force);
    List<TranscriptRespVO> getTranscripts(Long receptionId);
    TranscriptRespVO transcribe(TranscriptTranscribeReqVO reqVO);
    /** 直接上传音频字节转写（手机采集页 / 管理端文件上传）；音频只在内存中转发给 ASR，不落盘 */
    TranscriptRespVO transcribeUpload(Long receptionId, String audioName, String summary, String fileName, byte[] audioBytes);
    TranscriptRespVO updateTranscript(TranscriptUpdateReqVO reqVO);
    void deleteTranscript(Long id);
    CustomerJourneyRespVO getCustomerJourney(Long customerId);
}