/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.CustomerAppointmentStatusReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerAppointmentDO;
import jakarta.validation.Valid;

/**
 * 门店预约 Service
 *
 * 两条硬要求（原平台「门店预约」的价值全在这两条上，砍掉就退化成一张普通表）：
 *   1. 新建 / 改时间时做**时段冲突检测**：同门店同一时刻前后 N 分钟只能有一条有效预约。
 *      不检测的话前台会给两个客户约同一个 10:00，到店当天必然有人干等。
 *   2. 状态流转用**条件更新**（UPDATE ... WHERE status = 旧值），不是读-改-写。
 *      前台两个人同时点「已到店 / 已取消」时，后写的那个必须失败并提示刷新，
 *      而不是静默覆盖 —— 覆盖的结果是「客户来了但记录显示已取消」。
 */
public interface CustomerAppointmentService {

    /** 分页（日历选中某天 / 列表视图共用） */
    PageResult<CustomerAppointmentDO> getAppointmentPage(CustomerAppointmentPageReqVO reqVO);

    /** 详情 */
    CustomerAppointmentDO getAppointment(Long id);

    /** 新增，返回编号；会做时段冲突检测 */
    Long createAppointment(@Valid CustomerAppointmentSaveReqVO reqVO);

    /** 修改；只有待确认 / 已确认的预约允许改，改时间同样做冲突检测 */
    void updateAppointment(@Valid CustomerAppointmentSaveReqVO reqVO);

    /**
     * 状态流转
     *
     * 允许的流转：1→2/4、2→3/4/5，3/4/5 为终态。
     * expectStatus 参与 UPDATE 的 WHERE，用于发现「我看到的状态已经过期了」。
     */
    void updateAppointmentStatus(@Valid CustomerAppointmentStatusReqVO reqVO);

    /** 删除（逻辑删除） */
    void deleteAppointment(Long id);
}
