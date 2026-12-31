/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.dal.mysql.iot;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.saas.dal.dataobject.iot.HallConfigDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface HallConfigMapper extends BaseMapperX<HallConfigDO> {

    /** 一个租户只有一行；用 selectList 而不是 selectOne（见项目内统一约定） */
    default HallConfigDO selectCurrent() {
        List<HallConfigDO> list = selectList(new LambdaQueryWrapperX<HallConfigDO>()
                .orderByAsc(HallConfigDO::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }
}
