/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.plan;

import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareActivityReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.plan.vo.PlanShareActivityRespVO;

import java.util.List;

/**
 * 方案分享页活动时间线 Service。
 */
public interface PlanShareActivityService {

    /**
     * 公开端凭 token 上报活动（免登录）。
     *
     * <p>只允许翻页 / 停留两类主动上报；打开、回执、设备操作由各自链路内部记录，
     * 不走这个接口。token 无效 / 已撤销 / 已过期与分享取数同一套话术。
     *
     * @param token 分享令牌
     * @param reqVO 活动上报内容
     */
    void recordPublicActivity(String token, PlanShareActivityReqVO reqVO);

    /**
     * 管理端取活动时间线（新的在前）。planId 与 shareId 至少传一个；
     * 传 shareId 时先反查分享记录归属的方案，再做部门归属校验。
     *
     * @param planId  方案编号（可空）
     * @param shareId 分享记录编号（可空）
     * @param limit   条数上限（1..200，越界收敛到边界值）
     * @return 时间线条目（不含来源 IP / UA）
     */
    List<PlanShareActivityRespVO> list(Long planId, Long shareId, Integer limit);

    /**
     * 内部记录活动：打开 / 回执 / 设备操作等已在其他链路校验过 token 的场景。
     *
     * @param shareId      分享记录编号
     * @param planId       方案编号
     * @param tenantId     分享所属租户编号
     * @param activityType 活动类型（见 {@link cn.iocoder.yudao.module.saas.dal.dataobject.plan.PlanShareActivityDO}）
     * @param pageNo       翻页页码（可空）
     * @param dwellMs      停留毫秒（可空）
     * @param detail       活动详情（可空，截断 200 字符）
     */
    void recordInternal(Long shareId, Long planId, Long tenantId, String activityType, Integer pageNo,
                        Integer dwellMs, String detail);
}
