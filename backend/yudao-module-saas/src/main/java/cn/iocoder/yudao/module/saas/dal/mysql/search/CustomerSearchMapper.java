/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.search;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerDO;
import cn.iocoder.yudao.module.saas.util.DeptScopeUtils;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 全局搜索 - 客户检索 Mapper
 *
 * <p>独立于既有 {@code CustomerMapper}：只读搜索不改动原有业务查询；
 * 部门数据范围统一走 {@link DeptScopeUtils}，租户列由框架拦截器自动补。</p>
 */
@Mapper
public interface CustomerSearchMapper extends BaseMapperX<CustomerDO> {

    /**
     * 按关键词检索客户（姓名 / 公司名 / 客户编号 / 项目名称 / 手机号）。
     *
     * @param keyword 关键词（已去空白）
     * @param limit   单类上限
     */
    default List<CustomerDO> searchByKeyword(String keyword, int limit) {
        LambdaQueryWrapperX<CustomerDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.and(w -> w.like(CustomerDO::getName, keyword)
                .or().like(CustomerDO::getCompanyName, keyword)
                .or().like(CustomerDO::getCustomerNo, keyword)
                .or().like(CustomerDO::getProjectName, keyword)
                .or().like(CustomerDO::getPhone, keyword));
        DeptScopeUtils.applyDeptScope(wrapper, CustomerDO::getDeptId, null);
        wrapper.orderByDesc(CustomerDO::getId);
        wrapper.last("LIMIT " + limit);
        return selectList(wrapper);
    }
}
