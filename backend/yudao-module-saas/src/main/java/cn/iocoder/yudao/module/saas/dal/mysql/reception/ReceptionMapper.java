/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.reception;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.controller.admin.reception.vo.ReceptionPageReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ReceptionMapper extends BaseMapperX<ReceptionDO> {

    default PageResult<ReceptionDO> selectPage(ReceptionPageReqVO reqVO) {
        LambdaQueryWrapperX<ReceptionDO> wrapper = new LambdaQueryWrapperX<ReceptionDO>()
                .eqIfPresent(ReceptionDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ReceptionDO::getSource, reqVO.getSource())
                .eqIfPresent(ReceptionDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(ReceptionDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ReceptionDO::getOwnerUserId, reqVO.getOwnerUserId());
        if (reqVO.getKeyword() != null && !reqVO.getKeyword().isBlank()) {
            String kw = reqVO.getKeyword().trim();
            wrapper.and(w -> w.like(ReceptionDO::getReceptionNo, kw)
                    .or().like(ReceptionDO::getCustomerName, kw)
                    .or().like(ReceptionDO::getMobile, kw)
                    .or().like(ReceptionDO::getDemand, kw));
        }
        DeptScopeUtils.applyDeptScope(wrapper, ReceptionDO::getDeptId, reqVO.getDeptId());
        wrapper.orderByDesc(ReceptionDO::getId);
        return selectPage(reqVO, wrapper);
    }
}