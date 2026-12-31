/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.customer;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFieldDefDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 客户自定义字段定义 Mapper
 *
 * 所有查询条件都下推到 SQL，tenant_id 由 TenantLineInnerInterceptor 自动补（本 DO 已注册表信息）。
 * 不手写 tenant_id：手写会变成 `tenant_id = 1 AND tenant_id = 1`（见 CustomerMapper 注释里的坑）。
 */
@Mapper
public interface CustomerFieldDefMapper extends BaseMapperX<CustomerFieldDefDO> {

    /** 全部字段，按排序值升序；sort 相同时按 id 兜底，保证每次顺序稳定 */
    default List<CustomerFieldDefDO> selectListOrdered() {
        return selectList(new LambdaQueryWrapperX<CustomerFieldDefDO>()
                .orderByAsc(CustomerFieldDefDO::getSort)
                .orderByAsc(CustomerFieldDefDO::getId));
    }

    /**
     * 启用中的字段（客户表单渲染用）
     *
     * 客户表单只该出现「启用」的字段：停用的字段定义留着是为了保留历史值，
     * 不该继续出现在新增/编辑弹窗里逼业务员填。
     */
    default List<CustomerFieldDefDO> selectListEnabled() {
        return selectList(new LambdaQueryWrapperX<CustomerFieldDefDO>()
                .eq(CustomerFieldDefDO::getStatus, 0)
                .orderByAsc(CustomerFieldDefDO::getSort)
                .orderByAsc(CustomerFieldDefDO::getId));
    }

    /** 按编码查（唯一索引 uk_crm_field_key 保证最多一条；不用 selectOne，避开 cursor 路径） */
    default CustomerFieldDefDO selectByFieldKey(String fieldKey) {
        List<CustomerFieldDefDO> list = selectList(new LambdaQueryWrapperX<CustomerFieldDefDO>()
                .eq(CustomerFieldDefDO::getFieldKey, fieldKey)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 编码占用手数（排除自身，改自己时不算重复） */
    default Long selectCountByFieldKey(String fieldKey, Long excludeId) {
        return selectCount(new LambdaQueryWrapperX<CustomerFieldDefDO>()
                .eq(CustomerFieldDefDO::getFieldKey, fieldKey)
                .ne(excludeId != null, CustomerFieldDefDO::getId, excludeId));
    }

    /** 当前最大排序值，新增时接到末尾 */
    default Integer selectMaxSort() {
        List<CustomerFieldDefDO> list = selectList(new LambdaQueryWrapperX<CustomerFieldDefDO>()
                .orderByDesc(CustomerFieldDefDO::getSort)
                .last("LIMIT 1"));
        return list.isEmpty() || list.get(0).getSort() == null ? 0 : list.get(0).getSort();
    }
}
