/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerBatchResultVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPoolPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerPoolStatVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerTransferReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerTransferResultVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface CustomerService {

    /** 创建客户，返回编号 */
    Long createCustomer(@Valid CustomerSaveReqVO reqVO);

    /** 修改客户 */
    void updateCustomer(@Valid CustomerSaveReqVO reqVO);

    /** 删除客户（逻辑删除） */
    void deleteCustomer(Long id);

    /** 批量删除 */
    void deleteCustomerList(Collection<Long> ids);

    /** 获得客户 */
    CustomerDO getCustomer(Long id);

    /** 分页查询 */
    PageResult<CustomerDO> getCustomerPage(CustomerPageReqVO reqVO);

    /** 按编号批量取（供方案模块引用时校验） */
    List<CustomerDO> getCustomerList(Collection<Long> ids);

    // ==================== 客户池 / 分配 / 离职转移 ====================

    /** 公海客户分页（只返回 pool_status=2） */
    PageResult<CustomerDO> getPoolPage(@Valid CustomerPoolPageReqVO reqVO);

    /**
     * 捞取公海客户：分配给当前登录人
     *
     * 逐条校验公海状态，不在公海的跳过并计入失败明细（不做整批回滚）。
     */
    CustomerBatchResultVO claimPoolCustomers(Collection<Long> ids);

    /** 手动分配给指定业务员 */
    CustomerBatchResultVO assignCustomers(Collection<Long> ids, Long ownerId);

    /** 退回公海：清空归属人并累加 reclaim_count */
    CustomerBatchResultVO releaseCustomers(Collection<Long> ids);

    /** 客户池统计（全租户口径） */
    CustomerPoolStatVO getPoolStat();

    /** 离职转移预览：只统计不写库 */
    CustomerTransferResultVO previewTransfer(@Valid CustomerTransferReqVO reqVO);

    /** 离职转移：客户 + 项目的负责人整体换人 */
    CustomerTransferResultVO transferCustomers(@Valid CustomerTransferReqVO reqVO);

    /** 批量取用户姓名（列表页展示归属人用；id -> nickname） */
    Map<Long, String> getUserNicknameMap(Collection<Long> userIds);
}
