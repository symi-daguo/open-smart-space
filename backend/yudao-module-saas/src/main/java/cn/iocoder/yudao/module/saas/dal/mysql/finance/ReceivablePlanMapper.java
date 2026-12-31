/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.finance.vo.ReceivablePlanPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.ReceivablePlanDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * 应收台账 Mapper
 *
 * 分页与汇总共用一套字段过滤；部门数据范围统一走 {@link DeptScopeUtils#applyDeptScope}，
 * tenant_id 由 TenantLineInnerInterceptor 自动拼上。
 */
@Mapper
public interface ReceivablePlanMapper extends BaseMapperX<ReceivablePlanDO> {

    /** 状态：1 待收 */
    Integer STATUS_PENDING = 1;
    /** 状态：2 部分收款 */
    Integer STATUS_PARTIAL = 2;
    /** 状态：3 已收清 */
    Integer STATUS_SETTLED = 3;
    /** 状态：4 已取消 */
    Integer STATUS_CANCELLED = 4;

    default PageResult<ReceivablePlanDO> selectPage(ReceivablePlanPageReqVO reqVO) {
        return selectPage(reqVO, buildQuery(reqVO)
                // 应收日期近的排前面：台账先看「马上要收的」
                .orderByAsc(ReceivablePlanDO::getDueDate)
                .orderByDesc(ReceivablePlanDO::getId));
    }

    /** 汇总用：按项目 / 客户归集全量节点，聚合放在应用层做（BigDecimal 累加）；部门范围与分页同一口径 */
    default List<ReceivablePlanDO> selectListForSummary(Long projectId, Long customerId) {
        LambdaQueryWrapperX<ReceivablePlanDO> wrapper = new LambdaQueryWrapperX<ReceivablePlanDO>()
                .eqIfPresent(ReceivablePlanDO::getProjectId, projectId)
                .eqIfPresent(ReceivablePlanDO::getCustomerId, customerId);
        DeptScopeUtils.applyDeptScope(wrapper, ReceivablePlanDO::getDeptId, null);
        return selectList(wrapper);
    }

    /** 分页、筛选共用的查询条件 */
    private LambdaQueryWrapperX<ReceivablePlanDO> buildQuery(ReceivablePlanPageReqVO reqVO) {
        LambdaQueryWrapperX<ReceivablePlanDO> wrapper = new LambdaQueryWrapperX<ReceivablePlanDO>()
                .likeIfPresent(ReceivablePlanDO::getPlanName, reqVO.getKeyword())
                .eqIfPresent(ReceivablePlanDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ReceivablePlanDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(ReceivablePlanDO::getStage, reqVO.getStage());
        if (Boolean.TRUE.equals(reqVO.getOverdueOnly())) {
            // 仅看逾期：未收清（待收 / 部分收款）且应收日期早于今天
            wrapper.in(ReceivablePlanDO::getStatus, STATUS_PENDING, STATUS_PARTIAL)
                    .lt(ReceivablePlanDO::getDueDate, LocalDate.now());
        } else {
            wrapper.eqIfPresent(ReceivablePlanDO::getStatus, reqVO.getStatus());
        }
        DeptScopeUtils.applyDeptScope(wrapper, ReceivablePlanDO::getDeptId, reqVO.getDeptId());
        return wrapper;
    }
}
