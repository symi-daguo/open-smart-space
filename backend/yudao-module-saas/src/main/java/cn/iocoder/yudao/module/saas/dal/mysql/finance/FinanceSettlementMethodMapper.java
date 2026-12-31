/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.finance;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.finance.FinanceSettlementMethodDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface FinanceSettlementMethodMapper extends BaseMapperX<FinanceSettlementMethodDO> {

    /** 全量（含停用），配置页用 */
    default List<FinanceSettlementMethodDO> selectListAll() {
        return selectList(new LambdaQueryWrapperX<FinanceSettlementMethodDO>()
                .orderByAsc(FinanceSettlementMethodDO::getSort)
                .orderByAsc(FinanceSettlementMethodDO::getId));
    }

    /** 启用中的结算方式，供凭证表单下拉使用 */
    default List<FinanceSettlementMethodDO> selectListEnabled() {
        return selectList(new LambdaQueryWrapperX<FinanceSettlementMethodDO>()
                .eq(FinanceSettlementMethodDO::getStatus, 0)
                .orderByAsc(FinanceSettlementMethodDO::getSort)
                .orderByAsc(FinanceSettlementMethodDO::getId));
    }

    default FinanceSettlementMethodDO selectByCode(String code) {
        List<FinanceSettlementMethodDO> list = selectList(new LambdaQueryWrapperX<FinanceSettlementMethodDO>()
                .eq(FinanceSettlementMethodDO::getCode, code)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    default FinanceSettlementMethodDO selectByName(String name) {
        List<FinanceSettlementMethodDO> list = selectList(new LambdaQueryWrapperX<FinanceSettlementMethodDO>()
                .eq(FinanceSettlementMethodDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 当前默认结算方式；没有配置过默认时返回 null */
    default FinanceSettlementMethodDO selectDefault() {
        List<FinanceSettlementMethodDO> list = selectList(new LambdaQueryWrapperX<FinanceSettlementMethodDO>()
                .eq(FinanceSettlementMethodDO::getIsDefault, Boolean.TRUE)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 清掉所有默认标记（改默认值前先调）
     *
     * 库里 uk_fin_settlement_default 是按租户的部分唯一索引，
     * 「先清后置」的顺序错了会直接撞索引，所以这两步必须在同一个事务里。
     */
    default void clearDefault(Long excludeId) {
        LambdaUpdateWrapper<FinanceSettlementMethodDO> wrapper = new LambdaUpdateWrapper<>();
        wrapper.set(FinanceSettlementMethodDO::getIsDefault, Boolean.FALSE)
                .eq(FinanceSettlementMethodDO::getIsDefault, Boolean.TRUE);
        if (excludeId != null) {
            wrapper.ne(FinanceSettlementMethodDO::getId, excludeId);
        }
        update(null, wrapper);
    }

}
