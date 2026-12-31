/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.aftersale;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.aftersale.AftersaleTypeDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface AftersaleTypeMapper extends BaseMapperX<AftersaleTypeDO> {

    default List<AftersaleTypeDO> selectListOrdered() {
        return selectList(new LambdaQueryWrapperX<AftersaleTypeDO>()
                .orderByAsc(AftersaleTypeDO::getSort)
                .orderByAsc(AftersaleTypeDO::getId));
    }

    /** 同租户同名只允许一条；用 LIMIT 1 而不是 selectOne，避免历史脏数据直接抛异常 */
    default AftersaleTypeDO selectByName(String name) {
        List<AftersaleTypeDO> list = selectList(new LambdaQueryWrapperX<AftersaleTypeDO>()
                .eq(AftersaleTypeDO::getName, name)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

}
