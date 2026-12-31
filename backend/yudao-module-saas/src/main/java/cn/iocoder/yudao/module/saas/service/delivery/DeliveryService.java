/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.delivery;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.delivery.vo.DeliveryCheckSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.delivery.DeliveryCheckDO;

import java.util.Map;

public interface DeliveryService {
    PageResult<DeliveryCheckDO> page(PageParam page, Long projectId, Integer phase, Integer status, String keyword, Long deptId);
    DeliveryCheckDO get(Long id);
    Long save(DeliveryCheckSaveReqVO reqVO);
    void complete(Long id);
    void delete(Long id);
    Map<String, Object> stats(Long projectId);
}
