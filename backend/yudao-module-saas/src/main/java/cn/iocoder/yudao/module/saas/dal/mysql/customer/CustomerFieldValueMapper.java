/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.customer;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerFieldValueDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * 客户自定义字段值 Mapper
 *
 * 注意 deleted 是 @TableLogic：下面的 delete 方法实际发的是 UPDATE deleted=1，
 * 不是物理删除，所以「同一客户同一字段」的历史行会不断堆积。
 * 因此 sql/crm-customer-field-index.sql 建的是「WHERE deleted = 0」的部分唯一索引，
 * 而不是普通唯一索引（否则改一次字段值就撞一次唯一键）。
 */
@Mapper
public interface CustomerFieldValueMapper extends BaseMapperX<CustomerFieldValueDO> {

    /** 某个客户的全部扩展字段值 */
    default List<CustomerFieldValueDO> selectListByCustomerId(Long customerId) {
        if (customerId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<CustomerFieldValueDO>()
                .eq(CustomerFieldValueDO::getCustomerId, customerId));
    }

    /** 一批客户的字段值（列表页批量回填用，避免 N+1） */
    default List<CustomerFieldValueDO> selectListByCustomerIds(Collection<Long> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<CustomerFieldValueDO>()
                .in(CustomerFieldValueDO::getCustomerId, customerIds));
    }

    /** 清空某客户的全部扩展字段值（保存时整体替换：先删后插） */
    default int deleteByCustomerId(Long customerId) {
        return delete(new LambdaQueryWrapperX<CustomerFieldValueDO>()
                .eq(CustomerFieldValueDO::getCustomerId, customerId));
    }

    /** 批量清空（删客户 / 清客户池时连带） */
    default int deleteByCustomerIds(Collection<Long> customerIds) {
        if (customerIds == null || customerIds.isEmpty()) {
            return 0;
        }
        return delete(new LambdaQueryWrapperX<CustomerFieldValueDO>()
                .in(CustomerFieldValueDO::getCustomerId, customerIds));
    }

    /** 清空「某客户的某个字段」（保存时按 key 覆盖，先删后插） */
    default int deleteByCustomerIdAndFieldKey(Long customerId, String fieldKey) {
        return delete(new LambdaQueryWrapperX<CustomerFieldValueDO>()
                .eq(CustomerFieldValueDO::getCustomerId, customerId)
                .eq(CustomerFieldValueDO::getFieldKey, fieldKey));
    }

    /** 删字段定义时连带清值 */
    default int deleteByFieldKey(String fieldKey) {
        return delete(new LambdaQueryWrapperX<CustomerFieldValueDO>()
                .eq(CustomerFieldValueDO::getFieldKey, fieldKey));
    }

    /**
     * 字段编码改名时迁移历史值
     *
     * 编码是值表的关联键，改了编码不迁值，用户会看到「字段还在、值全没了」。
     * 用 UPDATE 而不是「读出来再插一遍」：值可能上万条，一条 UPDATE 更省事。
     */
    default int updateFieldKey(String oldFieldKey, String newFieldKey) {
        if (oldFieldKey == null || newFieldKey == null || oldFieldKey.equals(newFieldKey)) {
            return 0;
        }
        return update(null, new LambdaUpdateWrapper<CustomerFieldValueDO>()
                .eq(CustomerFieldValueDO::getFieldKey, oldFieldKey)
                .set(CustomerFieldValueDO::getFieldKey, newFieldKey));
    }
}
