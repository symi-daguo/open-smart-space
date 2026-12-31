/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.iot;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.iot.vo.DispatchReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.DispatchDO;

/**
 * 场景下发 Service
 *
 * 下发记录是审计凭据：只能新增，执行完回填一次结果，之后不可改、不可删。
 */
public interface DispatchService {

    /**
     * 下发场景（同步串行执行，整体最长 60 秒）
     *
     * @return 新建的下发记录编号
     */
    Long dispatch(DispatchReqVO reqVO);

    /**
     * 系统触发下发（场景自动触发器 / 定时任务用）
     *
     * 与 {@link #dispatch} 的唯一区别：**跳过实例授权校验**。
     * 授权是「人」的维度（canControl(userId, instanceId) 在 userId 为空时直接返回 false），
     * 定时任务没有登录人，走 dispatch 会被 GRANT_NO_CONTROL 拦住；
     * 而「谁配的场景、谁能改这个场景」在保存场景时已经由接口权限把关了。
     *
     * 除授权外全部复用同一条执行路径（同样的记录先落库、同样的 60 秒串行预算），
     * 不另写一套下发逻辑 —— 否则审计记录会出现两种格式。
     *
     * @return 新建的下发记录编号
     */
    Long dispatchBySystem(DispatchReqVO reqVO);

    /**
     * 重试一次失败的下发
     *
     * 不是修改原记录，而是新建一条（remark 写「重试自 #原id」），原记录原样保留。
     *
     * @return 新的下发记录编号
     */
    Long retry(Long id);

    /** 获得下发记录（不存在时抛业务异常） */
    DispatchDO getDispatch(Long id);

    /** 分页查询下发记录（不含 payload / result 两个大字段） */
    PageResult<DispatchDO> getDispatchPage(DispatchPageReqVO pageReqVO);

}
