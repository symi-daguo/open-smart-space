/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.customer;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerSearchFieldDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 客户搜索字段配置 Mapper
 *
 * 所有条件都下推到 SQL，tenant_id 与 deleted 由框架 / @TableLogic 自动追加，
 * 这里一行都不手写（手写 tenant_id 会变成 `tenant_id = 1 AND tenant_id = 1`）。
 *
 * 写法提醒：LambdaQueryWrapperX 继承 LambdaQueryWrapper，基类方法（eq/ge/last…）
 * 编译期返回的是 LambdaQueryWrapper，链式调用里再跟 xxxIfPresent 会找不到方法。
 * 所以凡是「基类 + X 方法」混用，一律拆成语句式，不图链式好看。
 */
@Mapper
public interface CustomerSearchFieldMapper extends BaseMapperX<CustomerSearchFieldDO> {

    /** 全部配置（配置页用，含停用项），按排序值升序；sort 相同时按 id 兜底保证顺序稳定 */
    default List<CustomerSearchFieldDO> selectListOrdered() {
        return selectList(new LambdaQueryWrapperX<CustomerSearchFieldDO>()
                .orderByAsc(CustomerSearchFieldDO::getSort)
                .orderByAsc(CustomerSearchFieldDO::getId));
    }

    /**
     * 启用中的配置（客户列表筛选区渲染用）
     *
     * 停用的行留着是为了保留配置历史，但绝不该继续出现在业务员的筛选区里。
     */
    default List<CustomerSearchFieldDO> selectListEnabled() {
        return selectList(new LambdaQueryWrapperX<CustomerSearchFieldDO>()
                .eq(CustomerSearchFieldDO::getEnabled, 1)
                .orderByAsc(CustomerSearchFieldDO::getSort)
                .orderByAsc(CustomerSearchFieldDO::getId));
    }

    /**
     * 按维度键查（唯一索引 uk_crm_search_field_key 保证最多一条）
     *
     * 不用 selectOne：底层走 cursor 路径，在部分驱动/连接池组合下会报
     * "A result was returned when none was expected"（同 CustomerMapper 的口径）。
     */
    default CustomerSearchFieldDO selectByFieldKey(String fieldKey) {
        List<CustomerSearchFieldDO> list = selectList(new LambdaQueryWrapperX<CustomerSearchFieldDO>()
                .eq(CustomerSearchFieldDO::getFieldKey, fieldKey)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 维度键占用手数（排除自身，改自己时不算重复） */
    default Long selectCountByFieldKey(String fieldKey, Long excludeId) {
        LambdaQueryWrapperX<CustomerSearchFieldDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(CustomerSearchFieldDO::getFieldKey, fieldKey);
        wrapper.ne(excludeId != null, CustomerSearchFieldDO::getId, excludeId);
        return selectCount(wrapper);
    }

    /** 当前最大排序值，新增时接到末尾 */
    default Integer selectMaxSort() {
        List<CustomerSearchFieldDO> list = selectList(new LambdaQueryWrapperX<CustomerSearchFieldDO>()
                .orderByDesc(CustomerSearchFieldDO::getSort)
                .last("LIMIT 1"));
        return list.isEmpty() || list.get(0).getSort() == null ? 0 : list.get(0).getSort();
    }
}
