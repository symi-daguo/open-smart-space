/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.module.saas.controller.admin.screen.vo.DeviceStatusRespVO;

public interface DeviceStatusService {

    /**
     * 设备状态汇总（免登录大屏用）
     *
     * @param projectId 门店，空则全部
     * @param domains   只统计这几类设备（后台可配），空则全部
     */
    DeviceStatusRespVO getStatus(Long projectId, java.util.List<String> domains);
}
