/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.delivery;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.delivery.DeliveryCheckDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface DeliveryCheckMapper extends BaseMapperX<DeliveryCheckDO> {
    default PageResult<DeliveryCheckDO> selectScopedPage(PageParam page, Long projectId, Integer phase, Integer status, String keyword, Long deptId) {
        LambdaQueryWrapperX<DeliveryCheckDO> wrapper = new LambdaQueryWrapperX<DeliveryCheckDO>()
                .eqIfPresent(DeliveryCheckDO::getProjectId, projectId)
                .eqIfPresent(DeliveryCheckDO::getPhase, phase)
                .eqIfPresent(DeliveryCheckDO::getStatus, status)
                .likeIfPresent(DeliveryCheckDO::getTitle, keyword);
        DeptScopeUtils.applyDeptScope(wrapper, DeliveryCheckDO::getDeptId, deptId);
        wrapper.orderByAsc(DeliveryCheckDO::getPhase).orderByDesc(DeliveryCheckDO::getId);
        return selectPage(page, wrapper);
    }

    default List<DeliveryCheckDO> selectByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<DeliveryCheckDO>()
                .eq(DeliveryCheckDO::getProjectId, projectId)
                .orderByAsc(DeliveryCheckDO::getPhase));
    }
}
