/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.EnergyOverviewRespVO;

public interface EnergyService {

    /**
     * 用电安全总览
     *
     * @param projectId 为空则统计全部（受实例授权范围限制）
     */
    EnergyOverviewRespVO getOverview(Long projectId);
}
