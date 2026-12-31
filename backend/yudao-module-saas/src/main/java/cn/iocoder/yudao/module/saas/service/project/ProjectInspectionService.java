/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectInspectionSubmitReqVO;

/**
 * 项目巡检单 Service
 *
 * 状态机：1 待巡检 → 2 已巡检（全合格）/ 3 有整改项（存在不合格项）→ 4 整改完成；1/2 → 5 已作废。
 *
 * 核心一条：巡检项不合格自动生成整改项。判定放服务端 —— 前端只要提交「哪几项不合格」，
 * 由服务端决定单据状态并落整改记录，避免「单据显示有整改项、整改表里却没有」的两套真相。
 */
public interface ProjectInspectionService {

    /** 1 待巡检 */
    int STATUS_PENDING = 1;
    /** 2 已巡检（全部合格） */
    int STATUS_INSPECTED = 2;
    /** 3 有整改项 */
    int STATUS_HAS_ISSUE = 3;
    /** 4 整改完成 */
    int STATUS_REWORK_DONE = 4;
    /** 5 已作废 */
    int STATUS_CANCELLED = 5;

    /** 1 定期巡检 */
    int TYPE_PERIODIC = 1;
    /** 2 专项巡检 */
    int TYPE_SPECIAL = 2;
    /** 3 整改复检 */
    int TYPE_RECHECK = 3;

    /** 整改项：1 待整改 */
    int ISSUE_PENDING = 1;
    /** 整改项：2 已整改 */
    int ISSUE_FIXED = 2;
    /** 整改项：3 已复检 */
    int ISSUE_RECHECKED = 3;

    /**
     * 创建巡检单（1 待巡检）
     *
     * @return 巡检单编号
     */
    Long createInspection(ProjectInspectionSaveReqVO reqVO);

    /** 修改巡检单：仅 1 待巡检 可改 */
    void updateInspection(ProjectInspectionSaveReqVO reqVO);

    PageResult<ProjectInspectionRespVO> getInspectionPage(ProjectInspectionPageReqVO reqVO);

    /** 详情（含巡检项与整改项） */
    ProjectInspectionRespVO getInspection(Long id);

    /** 提交巡检结果：1 待巡检 → 2 已巡检 / 3 有整改项，不合格项自动生成整改项 */
    void submitInspection(ProjectInspectionSubmitReqVO reqVO);

    /** 整改项推进：1 → 2 已整改 → 3 已复检；该单下全部整改项处理完则巡检单转 4 整改完成 */
    void updateIssueStatus(Long issueId, Integer status, String recheckNo, String remark);

    /** 作废：1 待巡检 / 2 已巡检 → 5 已作废（已有整改项的不能作废，否则整改项成孤儿） */
    void cancelInspection(Long id, String reason);

}
