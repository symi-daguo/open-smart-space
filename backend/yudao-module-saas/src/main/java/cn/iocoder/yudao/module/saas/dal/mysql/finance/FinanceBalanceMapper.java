/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.FinanceBalancePageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceBalanceDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface FinanceBalanceMapper extends BaseMapperX<FinanceBalanceDO> {

    default PageResult<FinanceBalanceDO> selectPage(FinanceBalancePageReqVO reqVO) {
        LambdaQueryWrapperX<FinanceBalanceDO> wrapper = new LambdaQueryWrapperX<FinanceBalanceDO>()
                .eqIfPresent(FinanceBalanceDO::getPeriod, reqVO.getPeriod())
                .eqIfPresent(FinanceBalanceDO::getStatus, reqVO.getStatus());
        // 部门范围：本部门 + 所有下级（组织树）。结存是按部门归档的，
        // 用 eq 的话总部账号看到的是「总部自己没有结存」，会以为归档丢了。
        DeptScopeUtils.applyDeptScope(wrapper, FinanceBalanceDO::getDeptId, reqVO.getDeptId());
        // 账期是 YYYY-MM 定长字符串，字典序即时间序
        wrapper.orderByDesc(FinanceBalanceDO::getPeriod).orderByDesc(FinanceBalanceDO::getId);
        return selectPage(reqVO, wrapper);
    }

    /** 归档去重用：唯一索引是最后一道闸，这里是第一道，给用户看得懂的提示 */
    default FinanceBalanceDO selectByDeptIdAndPeriod(Long deptId, String period) {
        List<FinanceBalanceDO> list = selectList(new LambdaQueryWrapperX<FinanceBalanceDO>()
                .eq(FinanceBalanceDO::getDeptId, deptId)
                .eq(FinanceBalanceDO::getPeriod, period)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
