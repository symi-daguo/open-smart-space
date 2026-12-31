/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptanceConfirmReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptanceRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectAcceptanceSaveReqVO;

/**
 * 项目验收单 Service
 *
 * 状态机：1 草稿 → 2 待确认 → 3 已通过 / 4 需整改 / 5 不通过；1/2 → 6 已作废。
 * 每个动作一个方法，不做成 update-status?id=&status=：
 *   确认结论不只是改状态 —— 通过要回写项目状态，不通过要强制填整改项，
 *   合并成一个「改状态」接口，这两件事一定会在某次重构里被漏掉（照抄 StockTakeService 的理由）。
 */
public interface ProjectAcceptanceService {

    /** 1 草稿 */
    int STATUS_DRAFT = 1;
    /** 2 待确认 */
    int STATUS_PENDING_CONFIRM = 2;
    /** 3 已通过 */
    int STATUS_PASSED = 3;
    /** 4 需整改 */
    int STATUS_REWORK = 4;
    /** 5 不通过 */
    int STATUS_REJECTED = 5;
    /** 6 已作废 */
    int STATUS_CANCELLED = 6;

    /**
     * 创建验收单（1 草稿）
     *
     * @return 验收单编号
     */
    Long createAcceptance(ProjectAcceptanceSaveReqVO reqVO);

    /** 修改验收单：仅草稿可改（把阶段改掉会重新做一次唯一性校验） */
    void updateAcceptance(ProjectAcceptanceSaveReqVO reqVO);

    PageResult<ProjectAcceptanceRespVO> getAcceptancePage(ProjectAcceptancePageReqVO reqVO);

    /** 详情 */
    ProjectAcceptanceRespVO getAcceptance(Long id);

    /** 提交确认：1 草稿 → 2 待确认 */
    void submitAcceptance(Long id);

    /** 确认结论：2 待确认 → 3 已通过 / 4 需整改 / 5 不通过；通过时回写项目状态 */
    void confirmAcceptance(ProjectAcceptanceConfirmReqVO reqVO);

    /** 作废：1 草稿 / 2 待确认 → 6 已作废 */
    void cancelAcceptance(Long id, String reason);

}
