/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.commission;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.commission.CommissionSettlementDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CommissionSettlementMapper extends BaseMapperX<CommissionSettlementDO> {
    default PageResult<CommissionSettlementDO> selectScopedPage(PageParam page, Integer status, String keyword, Long deptId) {
        LambdaQueryWrapperX<CommissionSettlementDO> wrapper = new LambdaQueryWrapperX<CommissionSettlementDO>()
                .eqIfPresent(CommissionSettlementDO::getStatus, status)
                .likeIfPresent(CommissionSettlementDO::getBatchNo, keyword);
        DeptScopeUtils.applyDeptScope(wrapper, CommissionSettlementDO::getDeptId, deptId);
        wrapper.orderByDesc(CommissionSettlementDO::getId);
        return selectPage(page, wrapper);
    }
}
