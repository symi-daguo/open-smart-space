/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchAssignReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.project.vo.ProjectDispatchSaveReqVO;

import java.math.BigDecimal;

/**
 * 项目派工单 Service
 *
 * 状态机：1 待派单 → 2 已派单 → 3 施工中 → 4 已完工 → 5 已结算；1/2/3 → 6 已作废。
 *
 * 为什么每个动作一个方法：
 *   派单要写派单人/派单时间并校验对象类型，开工/完工要补实际日期打点，结算要冻结工费，
 *   合并成 update-status?id=&status= 之后，这些「顺手要写的东西」一定会在某次改动里漏掉。
 */
public interface ProjectDispatchService {

    /** 1 待派单 */
    int STATUS_PENDING = 1;
    /** 2 已派单 */
    int STATUS_ASSIGNED = 2;
    /** 3 施工中 */
    int STATUS_WORKING = 3;
    /** 4 已完工 */
    int STATUS_FINISHED = 4;
    /** 5 已结算 */
    int STATUS_SETTLED = 5;
    /** 6 已作废 */
    int STATUS_CANCELLED = 6;

    /** 1 内部员工 */
    int WORKER_TYPE_INTERNAL = 1;
    /** 2 外部师傅 */
    int WORKER_TYPE_EXTERNAL = 2;

    /**
     * 创建派工单（1 待派单）
     *
     * @return 派工单编号
     */
    Long createDispatch(ProjectDispatchSaveReqVO reqVO);

    /** 修改派工单：待派单/已派单/施工中/已完工可改计划日期与工费；已结算不可改工费 */
    void updateDispatch(ProjectDispatchSaveReqVO reqVO);

    /**
     * 调整工费：已结算(5)后一律拒绝，其余未作废状态可改（返工加价、材料涨价都会发生）
     *
     * 单独成方法而不是并进 updateDispatch：工费是这条单据唯一涉及钱的字段，
     * 混在通用更新里，改备注的请求也可能顺手把金额一起改了，事后查不出是谁改的。
     */
    void changeLaborFee(Long id, BigDecimal laborFee);

    PageResult<ProjectDispatchRespVO> getDispatchPage(ProjectDispatchPageReqVO reqVO);

    ProjectDispatchRespVO getDispatch(Long id);

    /** 派单：1 待派单 → 2 已派单（指定人 + 计划日期 + 工费） */
    void assignDispatch(ProjectDispatchAssignReqVO reqVO);

    /** 开工：2 已派单 → 3 施工中，实际开工日打点 */
    void startDispatch(Long id);

    /** 完工：3 施工中 → 4 已完工，实际完工日打点 */
    void finishDispatch(Long id);

    /** 结算：4 已完工 → 5 已结算，之后工费冻结 */
    void settleDispatch(Long id, String remark);

    /** 作废：1/2/3 → 6 已作废（4/5 不可作废） */
    void cancelDispatch(Long id, String reason);

}
