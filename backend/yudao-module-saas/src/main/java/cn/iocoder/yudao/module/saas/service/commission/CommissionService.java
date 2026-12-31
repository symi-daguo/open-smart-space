/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.commission;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.commission.vo.CommissionRuleSaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.commission.vo.CommissionSettlementCreateReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionRuleDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionSettlementDO;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface CommissionService {
    List<CommissionRuleDO> listRules(Long deptId);
    Long saveRule(CommissionRuleSaveReqVO reqVO);
    void deleteRule(Long id);
    Map<String, Object> preview(Long ruleId, LocalDateTime beginTime, LocalDateTime endTime, Long deptId);
    Long createSettlement(CommissionSettlementCreateReqVO reqVO);
    PageResult<CommissionSettlementDO> pageSettlements(PageParam page, Integer status, String keyword, Long deptId);
    Map<String, Object> getSettlement(Long id);
    void confirmSettlement(Long id);
    void deleteSettlement(Long id);
}
