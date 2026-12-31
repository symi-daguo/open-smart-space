/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerChannelSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerChannelStatRespVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerChannelDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 获客渠道 Service
 *
 * 「渠道客户」页要回答的是「哪个渠道来的客户更值钱」，所以除了 CRUD
 * 还必须提供 {@link #getChannelStat()}：每个渠道的客户数 / 成交数 / 成交金额 / 转化率。
 * 只给客户列表加一个渠道下拉是没用的 —— 那只是换了个筛选维度，
 * 老板想知道的是「该把预算投到哪个渠道」。
 */
public interface CustomerChannelService {

    /** 全部渠道（管理弹窗用，含停用项），按 sort 升序 */
    List<CustomerChannelDO> getChannelList();

    /** 启用中的渠道（客户表单下拉用） */
    List<CustomerChannelDO> getEnabledChannelList();

    /** 新增，返回编号 */
    Long createChannel(@Valid CustomerChannelSaveReqVO reqVO);

    /** 修改 */
    void updateChannel(@Valid CustomerChannelSaveReqVO reqVO);

    /**
     * 删除
     *
     * 还有客户挂着这个渠道时拒绝，引导改成「停用」——
     * 删掉之后 crm_customer.channel_id 变成悬空指针，统计凭空少一批人且无法还原。
     */
    void deleteChannel(Long id);

    /**
     * 渠道转化统计（每个渠道一行，零客户的渠道也返回）
     *
     * 成交金额取「签约客户名下方案金额之和」，原因是本项目没有合同金额实体
     * （见 CustomerChannelStatRespVO 的口径说明）。
     */
    List<CustomerChannelStatRespVO> getChannelStat();
}
