/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.search;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.reception.ReceptionDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 全局搜索 - 接待登记检索 Mapper（只读，部门范围走 {@link DeptScopeUtils}）。
 * 返回的手机号在 Service 层脱敏后再出参，绝不下发原始号码。
 */
@Mapper
public interface ReceptionSearchMapper extends BaseMapperX<ReceptionDO> {

    default List<ReceptionDO> searchByKeyword(String keyword, int limit) {
        LambdaQueryWrapperX<ReceptionDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.and(w -> w.like(ReceptionDO::getCustomerName, keyword)
                .or().like(ReceptionDO::getMobile, keyword)
                .or().like(ReceptionDO::getReceptionNo, keyword));
        DeptScopeUtils.applyDeptScope(wrapper, ReceptionDO::getDeptId, null);
        wrapper.orderByDesc(ReceptionDO::getId);
        wrapper.last("LIMIT " + limit);
        return selectList(wrapper);
    }
}
