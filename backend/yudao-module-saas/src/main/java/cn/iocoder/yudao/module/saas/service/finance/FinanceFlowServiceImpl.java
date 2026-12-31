/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceFlowPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceFlowDO;
import cn.iocoder.yudao.module.saas.dal.mysql.finance.FinanceFlowMapper;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.saas.finance.FinanceErrorCode.FLOW_DEPT_NO_PERMISSION;

@Service
@Validated
@Slf4j
public class FinanceFlowServiceImpl implements FinanceFlowService {

    @Resource
    private FinanceFlowMapper financeFlowMapper;

    @Override
    public PageResult<FinanceFlowDO> getFlowPage(FinanceFlowPageReqVO reqVO) {
        // 数据范围收束：资金流水原来只靠前端传 deptId，改成 102 就能读别家流水
        reqVO.setDeptId(DeptScopeUtils.resolveScopeDeptId(reqVO.getDeptId()));
        return financeFlowMapper.selectPage(reqVO);
    }

    @Override
    public FinanceFlowDO getFlow(Long id) {
        FinanceFlowDO flow = financeFlowMapper.selectById(id);
        // 详情必须与分页同口径：原先按 id 直查能绕过部门收束，直接读到别家流水
        if (flow != null) {
            try {
                DeptScopeUtils.assertSameDept(flow.getDeptId());
            } catch (IllegalArgumentException e) {
                throw exception(FLOW_DEPT_NO_PERMISSION);
            }
        }
        return flow;
    }
}
