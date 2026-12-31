/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.customer;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.customer.CustomerSettingDictDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 客户设置字典 Mapper
 */
@Mapper
public interface CustomerSettingDictMapper extends BaseMapperX<CustomerSettingDictDO> {

    /** 全部字典（设置页用，含停用项），按分组 + 排序值升序 */
    default List<CustomerSettingDictDO> selectListOrdered() {
        return selectList(new LambdaQueryWrapperX<CustomerSettingDictDO>()
                .orderByAsc(CustomerSettingDictDO::getDictKey)
                .orderByAsc(CustomerSettingDictDO::getSort)
                .orderByAsc(CustomerSettingDictDO::getId));
    }

    /** 某一组的全部选项（含停用），设置页右侧列表 */
    default List<CustomerSettingDictDO> selectListByKey(String dictKey) {
        return selectList(new LambdaQueryWrapperX<CustomerSettingDictDO>()
                .eq(CustomerSettingDictDO::getDictKey, dictKey)
                .orderByAsc(CustomerSettingDictDO::getSort)
                .orderByAsc(CustomerSettingDictDO::getId));
    }

    /** 某一组里启用中的选项（客户表单下拉用） */
    default List<CustomerSettingDictDO> selectListEnabledByKey(String dictKey) {
        return selectList(new LambdaQueryWrapperX<CustomerSettingDictDO>()
                .eq(CustomerSettingDictDO::getDictKey, dictKey)
                .eq(CustomerSettingDictDO::getEnabled, 1)
                .orderByAsc(CustomerSettingDictDO::getSort)
                .orderByAsc(CustomerSettingDictDO::getId));
    }

    /** 同组同名的占用数（排除自身） */
    default Long selectCountByLabel(String dictKey, String dictLabel, Long excludeId) {
        LambdaQueryWrapperX<CustomerSettingDictDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(CustomerSettingDictDO::getDictKey, dictKey);
        wrapper.eq(CustomerSettingDictDO::getDictLabel, dictLabel);
        wrapper.ne(excludeId != null, CustomerSettingDictDO::getId, excludeId);
        return selectCount(wrapper);
    }

    /** 某组当前最大排序值，新增时接到末尾 */
    default Integer selectMaxSortByKey(String dictKey) {
        List<CustomerSettingDictDO> list = selectList(new LambdaQueryWrapperX<CustomerSettingDictDO>()
                .eq(CustomerSettingDictDO::getDictKey, dictKey)
                .orderByDesc(CustomerSettingDictDO::getSort)
                .last("LIMIT 1"));
        return list.isEmpty() || list.get(0).getSort() == null ? 0 : list.get(0).getSort();
    }
}
