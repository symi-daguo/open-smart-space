/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerOverviewRespVO;

/**
 * 客户全景（只读聚合）
 *
 * <p>把客户在方案 / 合同 / 项目 / 售后 / 设备五个板块里的关联数据汇总到一屏，
 * 数据范围与客户本身一致（跨部门按客户不存在处理）。
 */
public interface CustomerOverviewService {

    /**
     * 获得客户全景
     *
     * @param customerId 客户编号
     * @return 全景数据
     */
    CustomerOverviewRespVO getCustomerOverview(Long customerId);
}