/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.customer;

import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerFollowSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerLoseReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.customer.vo.follow.CustomerLostReasonStatVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFollowRecordDO;

import java.util.List;

/**
 * 客户跟进记录 / 丢单原因 Service
 */
public interface CustomerFollowService {

    /** 按客户编号取跟进记录（最新在前），校验客户存在且在当前账号数据范围内 */
    List<CustomerFollowRecordDO> listByCustomerId(Long customerId);

    /**
     * 新增跟进记录。
     * 同时回填客户主表：last_follow_time=now；next_follow_time 仅在传入时覆盖。
     *
     * @return 跟进记录编号
     */
    Long createFollow(CustomerFollowSaveReqVO reqVO);

    /** 逻辑删除跟进记录 */
    void deleteFollow(Long id);

    /** 标记流失（丢单）：status=4，写入原因 / 说明 / 流失时间；原因必填 */
    void loseCustomer(CustomerLoseReqVO reqVO);

    /** 丢单原因统计：仅 status=4 且未删除的客户，空原因归为 other */
    List<CustomerLostReasonStatVO> statLostReasons();

    /** 超期未跟进客户：next_follow_time < now 且 status≠4，按下次跟进时间升序 */
    List<CustomerDO> listOverdue(Integer limit);
}
