/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.aftersale;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleActionReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleLogRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersalePageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.aftersale.vo.AftersaleStatRespVO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 售后工单 Service
 *
 * 七个动作各自一个方法，而不是一个 updateStatus(id, status)：
 * 派单要带人、完成要带解决方式和金额，塞进同一个入口会让参数变成「一堆可空字段」，
 * 状态机也会退化成「前端说变几就变几」。
 */
public interface AftersaleService {

    /** 创建工单：状态落 1 待派单，工单号系统生成 */
    Long createAftersale(@Valid AftersaleSaveReqVO reqVO);

    /**
     * 系统自动建单（板块联动用）：与 {@link #createAftersale} 同一条落库逻辑，
     * 但不校验当前登录人的部门范围 —— 定时任务（告警扫描）没有登录上下文，
     * 走普通入口会被数据范围校验拦下。仅供后端内部联动调用，不对 Controller 暴露。
     */
    Long createAftersaleBySystem(@Valid AftersaleSaveReqVO reqVO);

    /** 修改工单：只允许 1 待派单 */
    void updateAftersale(@Valid AftersaleSaveReqVO reqVO);

    /** 删除工单（逻辑删除，日志保留） */
    void deleteAftersale(Long id);

    AftersaleRespVO getAftersale(Long id);

    PageResult<AftersaleRespVO> getAftersalePage(AftersalePageReqVO reqVO);

    /** 派单：1 → 2 */
    void assignAftersale(@Valid AftersaleActionReqVO reqVO);

    /** 接单：2 → 3，只有被派单的人能接 */
    void acceptAftersale(Long id);

    /** 到达：3 → 3，只记 arrive_time */
    void arriveAftersale(Long id);

    /** 完成：3 → 4，必须给解决方式 */
    void finishAftersale(@Valid AftersaleActionReqVO reqVO);

    /** 关单：4 → 5 */
    void closeAftersale(Long id);

    /** 退回：2/3 → 1，清空处理人 */
    void rejectAftersale(@Valid AftersaleActionReqVO reqVO);

    /** 取消：1/2 → 0 */
    void cancelAftersale(@Valid AftersaleActionReqVO reqVO);

    /** 流转日志（时间轴） */
    List<AftersaleLogRespVO> getLogList(Long ticketId);

    AftersaleStatRespVO getStat();

}
